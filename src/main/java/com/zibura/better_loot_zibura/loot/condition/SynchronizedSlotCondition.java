package com.zibura.better_loot_zibura.loot.condition;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.condition.LootConditionType;
import net.minecraft.loot.context.LootContext;
import net.minecraft.util.JsonHelper;
import net.minecraft.util.JsonSerializer;

public final class SynchronizedSlotCondition implements LootCondition {
    public static LootConditionType TYPE;

    private final long period;
    private final int minSlot;
    private final int maxSlot;

    public SynchronizedSlotCondition(long period, int minSlot, int maxSlot) {
        if (period <= 0) throw new IllegalArgumentException("period must be > 0");
        if (minSlot < 0 || maxSlot < minSlot || maxSlot >= period) {
            throw new IllegalArgumentException("invalid synchronized slot range: [" + minSlot + "," + maxSlot + "] / " + period);
        }
        this.period = period;
        this.minSlot = minSlot;
        this.maxSlot = maxSlot;
    }

    public long period() { return period; }
    public int minSlot() { return minSlot; }
    public int maxSlot() { return maxSlot; }

    @Override
    public boolean test(LootContext context) {
        long slot = Math.floorMod(context.getWorld().getTime(), period);
        return slot >= minSlot && slot <= maxSlot;
    }

    @Override
    public LootConditionType getType() { return TYPE; }

    public static LootCondition.Builder builder(long period, int minSlot, int maxSlot) {
        return () -> new SynchronizedSlotCondition(period, minSlot, maxSlot);
    }

    public static final class Serializer implements JsonSerializer<SynchronizedSlotCondition> {
        @Override
        public void toJson(JsonObject json, SynchronizedSlotCondition value, JsonSerializationContext context) {
            json.addProperty("period", value.period);
            json.addProperty("min_slot", value.minSlot);
            json.addProperty("max_slot", value.maxSlot);
        }

        @Override
        public SynchronizedSlotCondition fromJson(JsonObject json, JsonDeserializationContext context) {
            return new SynchronizedSlotCondition(
                    JsonHelper.getLong(json, "period"),
                    JsonHelper.getInt(json, "min_slot"),
                    JsonHelper.getInt(json, "max_slot")
            );
        }
    }
}
