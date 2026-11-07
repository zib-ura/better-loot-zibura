const treasure_map_item = [
    {
        id: "minecraft:map",
        ratio: 10,
        jsonFunction: [
            {
                "function": "minecraft:exploration_map",
                "destination": "minecraft:on_treasure_maps",
                "decoration": "minecraft:red_x",
                "zoom": 1,
                "skip_existing_chunks": false
            },
            {
                "function": "minecraft:set_name",
                "name": {
                    "translate": "filled_map.buried_treasure"
                },
                "target": "item_name"
            },
            {
                "function": "minecraft:filtered",
                "item_filter": {
                    "predicates": {
                        "minecraft:map_id": {}
                    }
                },
                "on_fail": {
                    "type": "minecraft:discard"
                }
            }
        ]
    }
];