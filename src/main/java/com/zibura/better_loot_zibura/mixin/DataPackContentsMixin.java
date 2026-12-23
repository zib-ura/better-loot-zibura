package com.zibura.better_loot_zibura.mixin;

import com.zibura.better_loot_zibura.loot.util.AllDataLoader;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.featuretoggle.FeatureSet;
import net.minecraft.server.DataPackContents;
import net.minecraft.server.command.CommandManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(DataPackContents.class)
public abstract class DataPackContentsMixin {
    // Publish the same snapshot before either the loot or recipe reloader starts.
    @Inject(method = "reload", at = @At("HEAD"))
    private static void betterLoot$loadData(ResourceManager manager,
            DynamicRegistryManager.Immutable registries, FeatureSet features,
            CommandManager.RegistrationEnvironment environment, int permissionLevel,
            Executor prepareExecutor, Executor applyExecutor,
            CallbackInfoReturnable<CompletableFuture<DataPackContents>> cir) {
        AllDataLoader.loadAllData(manager);
    }
}
