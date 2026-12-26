package com.zonlong.beloong.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.zonlong.beloong.BeLoongCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** One black-screen session. The caption clock is the only source of playback time. */
final class OpeningAudio {
    record Cue(String id, int start, int end, Float volume, Float pitch, int fadeIn, int fadeOut) {
        boolean valid(int promptAt) {
            return id != null && ResourceLocation.tryParse(id) != null
                    && start >= 0 && start < promptAt && fadeIn >= 0 && fadeOut >= 0
                    && (end == 0 ? fadeOut == 0 : end > start && end <= 120000
                        && start + (long) fadeIn + fadeOut <= end)
                    && (volume == null || volume > 0 && volume <= 1)
                    && (pitch == null || pitch >= .5f && pitch <= 2);
        }

        float gain(long time) {
            float gain = volume == null ? 1 : volume;
            if (fadeIn > 0) gain *= Math.clamp((time - start) / (float) fadeIn, 0f, 1f);
            if (fadeOut > 0) gain *= Math.clamp((end - time) / (float) fadeOut, 0f, 1f);
            return gain;
        }
    }

    static List<Cue> parse(JsonElement sounds, int promptAt) {
        if (sounds == null || sounds.isJsonNull()) return List.of();
        if (!sounds.isJsonArray() || sounds.getAsJsonArray().size() > 64) {
            BeLoongCore.LOGGER.warn("[BeLoong] opening: invalid sound list");
            return List.of();
        }
        Gson gson = new Gson();
        List<Cue> result = new ArrayList<>();
        for (var item : sounds.getAsJsonArray()) {
            try {
                Cue cue = gson.fromJson(item, Cue.class);
                if (cue != null && cue.valid(promptAt)) {
                    result.add(cue);
                    continue;
                }
            } catch (RuntimeException ignored) {
                // An invalid sound must never replace the captions with the fallback opening.
            }
            BeLoongCore.LOGGER.warn("[BeLoong] opening: ignoring invalid sound cue");
        }
        result.sort(Comparator.comparingInt(Cue::start));
        return List.copyOf(result);
    }

    private final List<Cue> cues;
    private final List<Voice> playing = new ArrayList<>();
    private int next;

    OpeningAudio(List<Cue> cues) {
        this.cues = cues;
    }

    void advance(long time, Consumer<Cue> play) {
        while (next < cues.size() && cues.get(next).start <= time) {
            Cue cue = cues.get(next++);
            if (cue.end == 0 || time < cue.end) play.accept(cue);
        }
    }

    void update(Minecraft client, long time) {
        if (playing.isEmpty() && next == cues.size()) return;
        SoundManager manager = client.getSoundManager();
        playing.removeIf(voice -> {
            if (voice.cue.end != 0 && time >= voice.cue.end) {
                voice.finish(manager);
                return true;
            }
            if (!manager.isActive(voice)) return true;
            voice.volumeAt(time);
            return false;
        });
        advance(time, cue -> {
            // Fade-ins may start silent, but never allocate a channel for a muted category.
            if (client.options.getSoundSourceVolume(SoundSource.VOICE) <= 0) return;
            ResourceLocation id = ResourceLocation.parse(cue.id);
            var event = manager.getSoundEvent(id);
            if (event == null || event.getWeight() == 0) return;
            Voice voice = new Voice(id, cue, time);
            playing.add(voice);
            manager.play(voice);
        });
    }

    // On focus loss cut current one-shots. Future cues resume with the caption clock.
    void interrupt(SoundManager manager) {
        for (Voice voice : playing) voice.finish(manager);
        playing.clear();
    }

    void skip() {
        next = cues.size();
    }

    private static final class Voice extends AbstractSoundInstance implements TickableSoundInstance {
        private final Cue cue;
        private boolean stopped;

        Voice(ResourceLocation id, Cue cue, long time) {
            super(id, SoundSource.VOICE, SoundInstance.createUnseededRandom());
            this.cue = cue;
            relative = true;
            attenuation = Attenuation.NONE;
            pitch = cue.pitch == null ? 1 : cue.pitch;
            volumeAt(time);
        }

        void volumeAt(long time) {
            volume = cue.gain(time);
        }

        void finish(SoundManager manager) {
            stopped = true;
            manager.stop(this);
        }

        @Override public boolean canStartSilent() { return cue.fadeIn > 0; }
        @Override public boolean isStopped() { return stopped; }
        @Override public void tick() { /* SoundEngine samples volume updated by the screen. */ }
    }
}
