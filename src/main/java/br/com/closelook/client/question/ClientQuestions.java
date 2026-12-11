package br.com.closelook.client.question;

import br.com.closelook.network.packets.S2CQuestionData;
import br.com.closelook.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Recebe os dados de perguntas e decide qual tela abrir/atualizar; executa a confirmação de acerto. */
public final class ClientQuestions {
    private ClientQuestions() {
    }

    public static void handle(S2CQuestionData.Kind kind, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = mc.screen;
        switch (kind) {
            case LIST -> {
                if (screen instanceof QuestionListScreen l && l.investigation().equals(data.getUUID("inv"))) l.update(data);
                else if (screen == null || screen instanceof QuestionScreen || screen instanceof QuestionListScreen
                        || screen instanceof br.com.closelook.client.screen.InvestigationScreen)
                    mc.setScreen(new QuestionListScreen(data));
            }
            case VIEW -> {
                if (screen instanceof QuestionScreen q && q.questionId().equals(data.getUUID("id"))) q.update(data);
                else if (screen instanceof QuestionEditScreen e && e.saving() && e.investigation().equals(data.getUUID("inv"))) mc.setScreen(new QuestionScreen(data));
                else if (screen == null || screen instanceof QuestionListScreen || screen instanceof QuestionScreen)
                    mc.setScreen(new QuestionScreen(data));
            }
            case SOLVED -> solved(data);
        }
    }

    private static void solved(CompoundTag t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String question = t.getString("question"), solver = t.getString("solver"), message = t.getString("message");
        boolean self = t.getBoolean("self"), winner = t.getBoolean("winner"), effect = t.getBoolean("effect");
        Component text;
        if (self) {
            Component base = message.isEmpty() ? Component.translatable("closelook.question.correct") : Component.literal(message);
            text = winner ? base.copy().append(" ").append(Component.translatable("closelook.question.winner_self")) : base;
        } else if (effect) {
            text = Component.translatable("closelook.question.solved_for_you", solver, question);
        } else if (winner) {
            text = Component.translatable("closelook.question.winner_other", solver,
                    question.isEmpty() ? t.getString("investigation") : question);
        } else if (question.isEmpty()) {
            text = Component.translatable("closelook.question.notify_public", solver, t.getString("investigation"));
        } else {
            text = Component.translatable("closelook.question.notify", solver, question);
        }
        mc.player.displayClientMessage(text.copy().withStyle(self || effect ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);

        String sound = t.getString("sound");
        ResourceLocation id = sound.isEmpty() ? null : ResourceLocation.tryParse(sound);
        if (id != null) {
            SoundEvent ev = ForgeRegistries.SOUND_EVENTS.getValue(id);
            if (ev == null) ev = SoundEvent.createVariableRangeEvent(id);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, 1f, br.com.closelook.config.CloseLookConfig.soundVolume()));
        }
        if (!effect || !br.com.closelook.config.CloseLookConfig.visualEffects()) return;
        switch (t.getString("visual")) {
            case "TITLE" -> {
                mc.gui.setTitle(text);
                if (!question.isEmpty()) mc.gui.setSubtitle(Component.literal(question).withStyle(ChatFormatting.GRAY));
                mc.gui.setTimes(5, 50, 15);
            }
            case "TOTEM" -> mc.gameRenderer.displayItemActivation(new ItemStack(ModItems.DOCUMENT.get()));
            case "PARTICLES" -> {
                var p = mc.player;
                for (int i = 0; i < 30; i++) {
                    double a = i / 30.0 * Math.PI * 2;
                    mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, p.getX() + Math.cos(a) * 0.8, p.getY() + 1 + (i % 5) * 0.2,
                            p.getZ() + Math.sin(a) * 0.8, 0, 0.05, 0);
                }
            }
            default -> {
            }
        }
    }
}
