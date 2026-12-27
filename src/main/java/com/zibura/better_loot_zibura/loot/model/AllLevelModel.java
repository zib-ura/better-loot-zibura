package com.zibura.better_loot_zibura.loot.model;

import com.google.gson.JsonElement;
import java.util.*;

public final class AllLevelModel {

    private AllLevelModel() {}

    public static class GroupDTO {
        public String groupName = "default";
        public double groupWeight = 1.0;
        public Integer min;
        public Integer max;
        public JsonElement damage;
        public List<Integer> enchantLevels;
        public Map<String, Integer> exactEnchants;
        public List<String> enchantRandomly;
        public JsonElement jsonFunction;
        public String potion;
        public List<ItemDTO> items = new ArrayList<>();
    }

    public static class ItemDTO {
        public String id;
        public String reference;
        public String type;
        public boolean empty = false;
        public double ratio = 1.0;
        public Integer min;
        public Integer max;
        public JsonElement damage;
        public Double randomChance;
        public List<Integer> enchantLevels;
        public Map<String, Integer> exactEnchants;
        public List<String> enchantRandomly;
        public JsonElement jsonFunction;
        public String potion;
    }
}