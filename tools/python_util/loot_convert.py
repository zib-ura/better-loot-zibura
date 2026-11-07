import json
import os
from pathlib import Path
import re
from python_util.version_profile import get_version_profile

# 统一过滤名单：解析这些变量时静默不支持的函数，并从最终输出中移除
FILTER_KEYS = {
    "carpenterData",
    "utility",
    "furniture",
    "materials",
    "sapling",
    "axes",
    "sawmills",
    "woods",
    "items",
    "groupWeight",
    "min",
    "max",
    "itemId",
    "colors",
    "biome",
    "condition",
    # "village_shepherd_content",
    "POTIONS_1_20_1",
    "POTIONS_1_21_1",
    "currentMCVersion",
    "allAvailableEnchantments",
}


# ----------------- 模版生成函数 -----------------
def build_seed_bundle_payload(
        bundle_id: str, seed_type_key: str, divisor: float
):
    return [{
        "id": bundle_id,
        "ratio": 10,
        "jsonFunction": [{
            "function": "better_loot_zibura:fill_seed_bundle",
            "seed_type_key": seed_type_key,
            "pool_divisor": divisor,
            "max_distinct_types": 12,
            "min_count": 1,
            "max_count": 3,
        }],
    }]


# ----------------- JS 代码清理与正则分词 -----------------
def strip_js_comments(text: str) -> str:
    """清理 JS 的单行注释 (//...) 与多行注释 (/*...*/)"""
    pattern = r"(//[^\n]*)|(/\*[\s\S]*?\*/)"
    return re.sub(pattern, "", text)


def tokenize_js(code: str):
    """将 JS 源码分解为 token 序列"""
    code = strip_js_comments(code)
    token_spec = [
        ("STRING", r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\''),
        ("NUMBER", r"-?\d+(?:\.\d+)?"),
        ("IDENT", r"[a-zA-Z_$][a-zA-Z0-9_$]*"),
        ("PUNCT", r"[{}()[\]:,=.]"),
        ("SKIP", r"\s+"),
    ]
    tok_regex = "|".join(f"(?P<{name}>{pattern})" for name, pattern in token_spec)
    tokens = []
    for mo in re.finditer(tok_regex, code):
        kind = mo.lastgroup
        val = mo.group()
        if kind != "SKIP":
            tokens.append((kind, val))
    return tokens


# ----------------- 语法树解析器 -----------------
class JSObjectParser:

    def __init__(self, tokens, source_name="<unknown>"):
        self.tokens = tokens
        self.pos = 0
        self.source_name = source_name
        self.suppress_errors = False

    def debug_error(self, message):
        """打印解析异常位置以及附近 token，方便定位源 JS 中的问题。"""
        if self.suppress_errors:
            return
        current = self.peek()
        start = max(0, self.pos - 5)
        end = min(len(self.tokens), self.pos + 6)
        nearby = self.tokens[start:end]
        print(
            f"[PARSE ERROR] file={self.source_name}, pos={self.pos}, "
            f"reason={message}, current_token={current}, nearby_tokens={nearby}"
        )

    def peek(self):
        if self.pos < len(self.tokens):
            return self.tokens[self.pos]
        return None

    def next_token(self):
        tok = self.peek()
        self.pos += 1
        return tok

    def parse_all(self):
        declarations = {}
        while self.pos < len(self.tokens):
            tok = self.peek()
            if tok and tok[1] in ("const", "let", "var"):
                self.next_token()
                var_name = self.next_token()[1]
                if self.peek() and self.peek()[1] == "=":
                    self.next_token()  # Skipping '='
                    # 这些变量最终会被 filter；解析它们仅用于正确推进 token，
                    # 期间不报告“不支持的函数”等解析提示。
                    old_suppress = self.suppress_errors
                    self.suppress_errors = var_name in FILTER_KEYS
                    try:
                        val = self.parse_value()
                    finally:
                        self.suppress_errors = old_suppress
                    declarations[var_name] = val
            else:
                self.pos += 1
        return declarations

    def parse_value(self):
        tok = self.peek()
        if not tok:
            return None

        kind, val = tok

        # # 数组: [ ... ]
        # if val == "[":
        #   self.next_token()
        #   arr = []
        #   while self.peek() and self.peek()[1] != "]":
        #     arr.append(self.parse_value())
        #     if self.peek() and self.peek()[1] == ",":
        #       self.next_token()
        #   if self.peek() and self.peek()[1] == "]":
        #     self.next_token()
        #   return arr
        # 数组: [ ... ]
        if val == '[':
            self.next_token()
            arr = []
            while self.peek() and self.peek()[1] != ']':
                arr.append(self.parse_value())
                if self.peek() and self.peek()[1] == ',':
                    self.next_token()
            if self.peek() and self.peek()[1] == ']':
                self.next_token()

            # 处理链式调用: [].concat(...)
            while self.peek() and self.peek()[1] == '.':
                self.next_token()  # Skipping '.'
                method_token = self.next_token()
                method_name = method_token[1] if method_token else None

                if method_name == 'concat' and self.peek() and self.peek()[1] == '(':
                    self.next_token()  # Skipping '('
                    while self.peek() and self.peek()[1] != ')':
                        arg_val = self.parse_value()
                        if arg_val is not None:
                            # 将 concat 传入的列表项追加到 arr 中
                            arr.append(arg_val)
                        if self.peek() and self.peek()[1] == ',':
                            self.next_token()
                    if self.peek() and self.peek()[1] == ')':
                        self.next_token()  # Skipping ')'
            return arr

        # 对象: { ... }
        elif val == "{":
            self.next_token()
            obj = {}
            while self.peek() and self.peek()[1] != "}":
                key_tok = self.next_token()
                key = key_tok[1].strip("\"'")
                if self.peek() and self.peek()[1] == ":":
                    self.next_token()
                else:
                    self.debug_error(f"Object property {key!r} is missing ':'")
                prop_val = self.parse_value()

                if key == "matchBiome":
                    obj["customCondition"] = {
                        "condition": "better_loot_zibura:match_biome_registry",
                        "registry_key": prop_val,
                    }
                else:
                    obj[key] = prop_val

                if self.peek() and self.peek()[1] == ",":
                    self.next_token()
            if self.peek() and self.peek()[1] == "}":
                self.next_token()
            return obj

        # 字符串
        elif kind == "STRING":
            self.next_token()
            return val[1:-1]

        # 数字
        elif kind == "NUMBER":
            self.next_token()
            return float(val) if "." in val else int(val)

        # 标识符 / 引用 / 函数调用
        elif kind == "IDENT":
            name = self.next_token()[1]

            # 属性访问
            while self.peek() and self.peek()[1] == ".":
                self.next_token()
                attr = self.next_token()[1]
                name = f"{name}_{attr}".replace("carpenterData_", "carpenter_")

            # 函数调用: getSeedBagConfig(...)
            if self.peek() and self.peek()[1] == "(":
                self.next_token()
                args = []
                while self.peek() and self.peek()[1] != ")":
                    args.append(self.parse_value())
                    if self.peek() and self.peek()[1] == ",":
                        self.next_token()
                if self.peek() and self.peek()[1] == ")":
                    self.next_token()

                if name == "getSeedBagConfig":
                    bundle_id = args[0]
                    seed_key = args[1]
                    divisor = 1.0
                    return build_seed_bundle_payload(bundle_id, seed_key, divisor)

                # 未支持的函数调用：打印调试信息，然后保持原行为返回 None
                self.debug_error(f"Unsupported function call: {name}(), args={args!r}")
                return None

            # 特殊关键字
            if name == "true":
                return True
            if name == "false":
                return False
            if name == "null":
                return None

            return name

        else:
            self.debug_error(f"Unable to parse token {tok!r}")
            self.next_token()
            return None



# ----------------- Matrix DSL expansion -----------------
def _resolve_dsl_reference(value, all_vars):
    """Resolve top-level const references only inside matrix DSL metadata."""
    if isinstance(value, str) and value in all_vars:
        return all_vars[value]
    return value


def _format_matrix_string(value, row, prefix):
    if not isinstance(value, str):
        return value
    return value.replace("{row}", str(row)).replace("{prefix}", str(prefix))


def _expand_group_to_pool_matrix(name, config, all_vars):
    rows = _resolve_dsl_reference(config.get("rows"), all_vars)
    columns = _resolve_dsl_reference(config.get("columns"), all_vars)
    weights = _resolve_dsl_reference(config.get("weights"), all_vars)
    pattern = config.get("outputPattern")
    prefix = config.get("prefix", "")
    if not isinstance(rows, list) or not isinstance(columns, list) or not isinstance(weights, list) or not isinstance(pattern, str):
        raise ValueError(f"{name}: invalid weight matrix schema")
    if len(rows) != len(weights):
        raise ValueError(f"{name}: rows={len(rows)} but weight rows={len(weights)}")
    result = {}
    for row, row_weights in zip(rows, weights):
        if not isinstance(row_weights, list) or len(row_weights) != len(columns):
            raise ValueError(f"{name}/{row}: weight count does not match columns")
        groups = []
        for column, weight in zip(columns, row_weights):
            if not isinstance(column, dict):
                raise ValueError(f"{name}: every column must be an object")
            group = dict(column)
            group["groupWeight"] = weight
            groups.append(group)
        result[_format_matrix_string(pattern, row, prefix)] = groups
    return result


def _expand_pool_to_content_matrix(name, config, all_vars):
    """Expand Pool-to-Content matrix; supports columns+rolls and legacy contents."""
    rows = _resolve_dsl_reference(config.get("rows"), all_vars)
    pattern = config.get("outputPattern")
    prefix = config.get("prefix", "")

    if not isinstance(rows, list) or not isinstance(pattern, str):
        raise ValueError(f"{name}: invalid content matrix schema")

    # Preferred compact schema:
    # columns: [pool1, pool2, ...]
    # rolls:  [[[min,max], null, ...], ...]
    # null = pool absent; [0,0] = explicit zero-roll entry.
    if "columns" in config or "rolls" in config:
        columns = _resolve_dsl_reference(config.get("columns"), all_vars)
        rolls = _resolve_dsl_reference(config.get("rolls"), all_vars)

        if not isinstance(columns, list) or not isinstance(rolls, list):
            raise ValueError(f"{name}: columns and rolls must both be arrays")
        if len(rows) != len(rolls):
            raise ValueError(f"{name}: rows={len(rows)} but roll rows={len(rolls)}")

        result = {}
        for row, roll_row in zip(rows, rolls):
            if not isinstance(roll_row, list):
                raise ValueError(f"{name}/{row}: roll row must be an array")
            if len(roll_row) != len(columns):
                raise ValueError(
                    f"{name}/{row}: columns={len(columns)} but rolls={len(roll_row)}"
                )

            expanded = []
            for pool, roll_range in zip(columns, roll_row):
                if roll_range is None:
                    continue
                if not isinstance(roll_range, list) or len(roll_range) not in (2, 3):
                    raise ValueError(
                        f"{name}/{row}: expected [min, max, condition?] or null"
                    )

                min_rolls, max_rolls = roll_range[:2]

                entry = [
                    _format_matrix_string(pool, row, prefix),
                    min_rolls,
                    max_rolls,
                ]

                if len(roll_range) == 3:
                    if not isinstance(roll_range[2], dict):
                        raise ValueError(f"{name}/{row}: condition must be an object")
                    entry.append(roll_range[2])

                expanded.append(entry)

            result[_format_matrix_string(pattern, row, prefix)] = expanded
        return result

    # Backward compatibility with the old contents schema.
    contents = _resolve_dsl_reference(config.get("contents"), all_vars)
    if not isinstance(contents, list):
        raise ValueError(
            f"{name}: content matrix requires either columns+rolls or contents"
        )
    if len(rows) != len(contents):
        raise ValueError(f"{name}: rows={len(rows)} but content rows={len(contents)}")

    result = {}
    for row, entries in zip(rows, contents):
        if not isinstance(entries, list):
            raise ValueError(f"{name}/{row}: content row must be an array")
        expanded = []
        for entry in entries:
            if not isinstance(entry, list) or len(entry) not in (3, 4):
                raise ValueError(
                    f"{name}/{row}: expected [pool, min, max, condition?]"
                )

            pool, min_rolls, max_rolls = entry[:3]

            item = [
                _format_matrix_string(pool, row, prefix),
                min_rolls,
                max_rolls,
            ]

            if len(entry) == 4:
                if not isinstance(entry[3], dict):
                    raise ValueError(f"{name}/{row}: condition must be an object")
                item.append(entry[3])

            expanded.append(item)
        result[_format_matrix_string(pattern, row, prefix)] = expanded
    return result

def _expand_content_to_table_matrix(name, config, all_vars):
    rows = _resolve_dsl_reference(config.get("rows"), all_vars)
    weights = _resolve_dsl_reference(config.get("weights"), all_vars)
    prefix = config.get("prefix", "")
    output = config.get("output")
    content_pattern = config.get("contentPattern", "{prefix}_{row}_content")
    extra = config.get("extra", [])
    if not isinstance(rows, list) or not isinstance(weights, list) or not isinstance(output, str):
        raise ValueError(f"{name}: invalid household weight matrix schema")
    if len(rows) != len(weights):
        raise ValueError(f"{name}: rows={len(rows)} but weights={len(weights)}")
    data = [[_format_matrix_string(content_pattern, row, prefix), weight] for row, weight in zip(rows, weights)]
    if not isinstance(extra, list):
        raise ValueError(f"{name}: extra must be an array")
    data.extend(extra)
    return {output: data}


def expand_matrix_dsl(all_vars: dict) -> dict:
    """Expand recognized matrix DSL definitions into registry entries (optional legacy path)."""
    result = dict(all_vars)
    helper_keys = set()
    for name, config in list(all_vars.items()):
        if not name.endswith("_matrix") or not isinstance(config, dict):
            continue
        matrix_type = config.get("matrixType")
        if matrix_type == "groupToPool":
            expanded = _expand_group_to_pool_matrix(name, config, all_vars)
        elif matrix_type == "poolToContent":
            expanded = _expand_pool_to_content_matrix(name, config, all_vars)
        elif matrix_type == "contentToTable":
            expanded = _expand_content_to_table_matrix(name, config, all_vars)
        else:
            continue
        result.update(expanded)
        result.pop(name, None)
        rows_ref = config.get("rows")
        if isinstance(rows_ref, str) and rows_ref in all_vars:
            helper_keys.add(rows_ref)
    for key in helper_keys:
        result.pop(key, None)
    return result

# ----------------- 26.3 格式转换 -----------------
def _convert_26_3_node(value):
    """递归把旧 Loot JSON 结构转换为 26.3 使用的新字段结构。"""
    if isinstance(value, list):
        return [_convert_26_3_node(item) for item in value]

    if not isinstance(value, dict):
        return value

    # 先递归转换普通字段；conditions/functions 在下面单独处理。
    result = {}
    for key, item in value.items():

        if key in ("conditions", "functions"):
            continue

        new_key = key
        # predicate/function 对象内部的类型字段改为 type。
        if key in ("condition", "function") and isinstance(item, str):
            new_key = "type"

        result[new_key] = _convert_26_3_node(item)

    # conditions -> condition
    if "conditions" in value:
        raw_conditions = value["conditions"]
        conditions = _convert_26_3_node(raw_conditions)

        if isinstance(conditions, list):
            if len(conditions) == 1:
                result["condition"] = conditions[0]
            elif len(conditions) > 1:
                result["condition"] = {
                    "type": "minecraft:all_of",
                    "terms": conditions,
                }
        elif conditions is not None:
            # 容错：如果输入并非数组，也按单条件处理。
            result["condition"] = conditions

    # functions -> modifier
    if "functions" in value:
        raw_functions = value["functions"]
        modifiers = _convert_26_3_node(raw_functions)

        if isinstance(modifiers, list):
            if len(modifiers) == 1:
                result["modifier"] = modifiers[0]
            elif len(modifiers) > 1:
                result["modifier"] = modifiers
        elif modifiers is not None:
            result["modifier"] = modifiers

    return result


def _normalize_1201_map_decoration(value):
    """仅为 1.20.1 修正 red_x 装饰 ID，其余键和值均保留。"""
    if isinstance(value, list):
        return [_normalize_1201_map_decoration(item) for item in value]
    if isinstance(value, dict):
        return {
            key: (
                "red_x" if key == "decoration" and item == "minecraft:red_x"
                else _normalize_1201_map_decoration(item)
            )
            for key, item in value.items()
        }
    return value


def convert_to_version_format(data, version: str):
    """按目标 Minecraft 版本转换最终输出格式。"""
    profile = get_version_profile(version)
    if version == "1.20.1":
        data = _normalize_1201_map_decoration(data)
    if profile.loot_condition_modifier_format:
        return _convert_26_3_node(data)
    return data


def _adapt_filtered_functions(data, version: str):
    """全局兼容 jsonFunction 中的 filtered，不依赖文件名或物品 ID。"""
    parsed = get_version_profile(version).parsed
    supported = parsed.at_least("1.21.11")
    modern = parsed.at_least("26.3")

    def function_id(node):
        if isinstance(node, dict):
            return node.get("type", node.get("function"))
        return None

    def normalize_nested_function(node):
        """统一 filtered 内嵌 on_pass/on_fail 函数的判别字段。"""
        if isinstance(node, list):
            return [normalize_nested_function(child) for child in node]
        if not isinstance(node, dict):
            return node
        result = {}
        for key, value in node.items():
            if key in ("function", "type") and isinstance(value, str) and value.startswith("minecraft:"):
                key = "type" if modern else "function"
            result[key] = normalize_nested_function(value)
        return result

    def visit(node):
        if isinstance(node, list):
            return [visit(child) for child in node]
        if not isinstance(node, dict):
            return node
        result = {key: visit(value) for key, value in node.items()}
        functions = result.get("jsonFunction")
        if isinstance(functions, list):
            adapted = []
            for func in functions:
                if function_id(func) == "minecraft:filtered":
                    if not supported:
                        continue
                    func = normalize_nested_function(func)
                adapted.append(func)
            result["jsonFunction"] = adapted
        elif function_id(functions) == "minecraft:filtered":
            result["jsonFunction"] = normalize_nested_function(functions) if supported else None
        return result

    return visit(data)


def _adapt_treasure_map_item(data, version: str):
    """仅对 treasure_map_item.js 适配藏宝图 ID、名称和 destination。"""
    modern = get_version_profile(version).parsed.at_least("26.3")

    def function_id(node):
        if isinstance(node, dict):
            return node.get("type", node.get("function"))
        return None

    def visit(node):
        if isinstance(node, list):
            return [visit(child) for child in node]
        if not isinstance(node, dict):
            return node
        result = {key: visit(value) for key, value in node.items()}
        functions = result.get("jsonFunction")
        if (result.get("id") in ("minecraft:map", "minecraft:buried_treasure_map")
                and isinstance(functions, list)
                and any(function_id(f) == "minecraft:exploration_map" for f in functions)):
            for func in functions:
                if function_id(func) == "minecraft:exploration_map":
                    func["destination"] = ("#minecraft:on_treasure_maps" if modern
                                           else "minecraft:on_treasure_maps")
            if modern:
                result["id"] = "minecraft:buried_treasure_map"
                result["jsonFunction"] = [
                    f for f in functions
                    if not (function_id(f) == "minecraft:set_name"
                            and f.get("name") == {"translate": "filled_map.buried_treasure"})
                ]
        return result

    return visit(data)


# ----------------- 矩阵友好的 JSON 格式化 -----------------
def dump_readable_json(value, file, indent=2):
    """保持普通 JSON 缩进；矩阵 weights/rolls 每行紧凑显示。"""
    def render(node, depth=0, key=None):
        pad = " " * (depth * indent)
        child_pad = " " * ((depth + 1) * indent)
        if isinstance(node, dict):
            if not node:
                return "{}"
            entries = [
                child_pad + json.dumps(k, ensure_ascii=False) + ": "
                + render(v, depth + 1, k)
                for k, v in node.items()
            ]
            return "{\n" + ",\n".join(entries) + "\n" + pad + "}"
        if isinstance(node, list):
            if not node:
                return "[]"
            if key in ("weights", "rolls") and all(isinstance(row, list) for row in node):
                rows = [child_pad + json.dumps(row, ensure_ascii=False) for row in node]
                return "[\n" + ",\n".join(rows) + "\n" + pad + "]"
            entries = [child_pad + render(item, depth + 1) for item in node]
            return "[\n" + ",\n".join(entries) + "\n" + pad + "]"
        return json.dumps(node, ensure_ascii=False)

    file.write(render(value) + "\n")


# 新版 Java 模板 DSL：Python 只做语法转换，不在这里实例化模板。
# param: 单个键，值为字符串数组或指向 registry 数组的字符串。
# output: 可在任意层级出现，由 Java 在模板上下文中注册生成的键。
# 注意：旧配置中的 item 模板可能仍使用标量 param，因此仅对显式
# 使用 output 的新版调用做严格检查，避免转换历史文件时突然中断。
def validate_output_template_calls(value, path="root"):
    if isinstance(value, list):
        for index, child in enumerate(value):
            validate_output_template_calls(child, f"{path}[{index}]")
    elif isinstance(value, dict):
        if "template" in value and "output" in value:
            if not isinstance(value["template"], str) or not isinstance(value["output"], str):
                raise ValueError(f"{path}: template/output 必须为字符串")
            if "param" in value:
                params = value["param"]
                if not isinstance(params, dict) or len(params) != 1:
                    raise ValueError(f"{path}: param 必须恰好包含一个参数键")
                argument = next(iter(params.values()))
                if not (isinstance(argument, str) or
                        (isinstance(argument, list) and all(isinstance(x, str) for x in argument))):
                    raise ValueError(f"{path}: param 必须是字符串数组或数组 registry 引用")
        for key, child in value.items():
            validate_output_template_calls(child, f"{path}.{key}")


# ----------------- 主流程处理 -----------------
def convert_js_to_dict(js_code: str, source_name: str = "<unknown>") -> dict:
    tokens = tokenize_js(js_code)
    parser = JSObjectParser(tokens, source_name=source_name)
    all_vars = parser.parse_all()
    # Matrix DSL is compiled by Java at datapack reload time.

    converted = {k: v for k, v in all_vars.items() if k not in FILTER_KEYS}
    # 保留嵌套 template/param/output 的原始结构供 Java 运行时处理。
    validate_output_template_calls(converted, source_name)
    return converted


def process_folder(
        input_folder,
        output_folder,
        version="1.21.1"
):
    """转换 Loot 配置；26.3 会额外转换 condition/modifier 新格式。"""

    in_dir = Path(input_folder)
    out_dir = Path(output_folder)

    if not in_dir.exists():
        print(f"[!] Input directory not found: {in_dir}")
        return

    out_dir.mkdir(parents=True, exist_ok=True)
    converted_count = 0

    for root, _, files in os.walk(in_dir):
        for file in files:
            if not file.endswith(".js"):
                continue

            # 跳过已经单独处理的几个特殊配置 js 文件
            if file in (
                    "0tableToClear.js",
                    "modifiersToRemove.js",
                    "crate_and_bag.js",
                    "recipesToRemove.js",
            ):
                continue

            src_path = Path(root) / file
            rel_path = src_path.relative_to(in_dir)
            dest_path = (out_dir / rel_path).with_suffix(".json")

            dest_path.parent.mkdir(parents=True, exist_ok=True)

            try:
                with open(src_path, "r", encoding="utf-8") as f:
                    content = f.read()

                result_dict = convert_js_to_dict(
                    content,
                    source_name=str(rel_path)
                )

                result_dict = _adapt_filtered_functions(result_dict, version)
                if src_path.name == "treasure_map_item.js":
                    result_dict = _adapt_treasure_map_item(result_dict, version)

                result_dict = convert_to_version_format(
                    result_dict,
                    version
                )

                with open(dest_path, "w", encoding="utf-8") as f:
                    dump_readable_json(result_dict, f, indent=2)

                converted_count += 1

            except Exception as e:
                print(
                    f"[FAILED]: {rel_path}, "
                    f"error: {e}"
                )

    print(
        f"Loot-to-JSON conversion completed; "
        f"converted {converted_count} files -> {out_dir}"
    )


if __name__ == "__main__":
    process_folder()

