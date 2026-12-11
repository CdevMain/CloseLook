package br.com.closelook.network.dto;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Resultado da pesquisa de jogadores para convite. */
public record PlayerMatch(UUID id, String name, boolean online) {
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeUtf(name);
        buf.writeBoolean(online);
    }

    public static PlayerMatch read(FriendlyByteBuf buf) {
        return new PlayerMatch(buf.readUUID(), buf.readUtf(), buf.readBoolean());
    }
}
