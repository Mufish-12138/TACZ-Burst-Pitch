package cn.blockforge.taczpitch.client;

import cn.blockforge.taczpitch.PitchShiftConfig;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.client.resource.pojo.display.SoundData;
import com.tacz.guns.client.sound.SoundPlayManager;
import com.tacz.guns.sound.SoundManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = SoundPlayManager.class, remap = false)
abstract class SoundPlayManagerMixin {
    // TaCZ resolves pack-specific volume and pitch here for both local and network shots.
    @ModifyArgs(method = "playClientSound(Lnet/minecraft/world/entity/Entity;Lcom/tacz/guns/client/resource/pojo/display/SoundData;FFIZIZZ)Lcom/tacz/guns/client/sound/GunSoundInstance;",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/client/sound/SoundPlayManager;playClientSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/resources/Identifier;FFIZIZZ)Lcom/tacz/guns/client/sound/GunSoundInstance;"))
    private static void taczPitch$shape(Args args, Entity entity, SoundData sound, float volume,
            float pitch, int distance, boolean mono, int limit, boolean tracking, boolean relative) {
        if (!(entity instanceof Player player) || !PitchShiftConfig.SPEC.isLoaded()
                || !PitchShiftConfig.ENABLED.get()) {
            return;
        }
        var stack = player.getMainHandItem();
        var gun = IGun.getIGunOrNull(stack);
        if (gun == null) {
            return;
        }
        var display = TimelessAPI.getGunDisplay(stack).orElse(null);
        if (display == null) {
            return;
        }
        // Match the actual sound definition so a reload reusing the same OGG stays intact.
        boolean normal = sound == display.getSoundData(SoundManager.SHOOT_SOUND)
                || sound == display.getSoundData(SoundManager.SHOOT_3P_SOUND);
        boolean silenced = sound == display.getSoundData(SoundManager.SILENCE_SOUND)
                || sound == display.getSoundData(SoundManager.SILENCE_3P_SOUND);
        if (!normal && !(silenced && PitchShiftConfig.AFFECT_SILENCED.get())) {
            return;
        }
        int burstMode = gun.getFireMode(stack) == FireMode.BURST ? 1 : -1;
        int ammo = gun.getCurrentAmmoCount(stack);
        float nominal = sound.hasPitch() ? sound.getPitch() : Float.NaN;
        var id = player.getUUID();
        int index = BurstPitchTracker.registerShot(id, sound.getSound(), burstMode, nominal);
        float resolvedPitch = args.get(3);
        float resolvedVolume = args.get(2);
        args.set(3, BurstPitchTracker.pitchFor(id, sound.getSound(), index, resolvedPitch, ammo));
        // TaCZ squares non-relative volume after distance attenuation.
        float gain = BurstPitchTracker.volumeFor(index, ammo);
        args.set(2, resolvedVolume * (relative ? gain : (float) Math.sqrt(gain)));
        args.set(6, PitchShiftConfig.MAX_SIMULTANEOUS_SHOTS.get());
    }
}
