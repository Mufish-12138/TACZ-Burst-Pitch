package cn.blockforge.taczpitch;

import fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.fml.config.ModConfig;
import net.fabricmc.api.ClientModInitializer;

public final class TaczBurstPitchMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ConfigRegistry.INSTANCE.register("tacz_burst_pitch", ModConfig.Type.CLIENT,
                PitchShiftConfig.SPEC, "tacz_burst_pitch-client.toml");
    }
}
