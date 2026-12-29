package com.carpet.fzy.network;

import com.carpet.fzy.projection.MaterialPreprocessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

/**
 * 投影材料清单通道。
 *
 * 接收：服务端 registerGlobalReceiver。
 * 发送：Litematica 侧反射调用 sendFromClient()，由本 mod 用自己的 payload 类发包，
 *       避免"两个 mod 各自定义 payload 类、同频道 id 导致 ClassCastException"的问题。
 */
public final class ProjectionNetwork {
    private ProjectionNetwork() {}

    public static final Identifier CHANNEL_ID =
            Identifier.fromNamespaceAndPath("carpet-fzy-addition", "projection_materials");

    public record ProjectionMaterialsPayload(String data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ProjectionMaterialsPayload> TYPE =
                new CustomPacketPayload.Type<>(CHANNEL_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, ProjectionMaterialsPayload> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8,
                        ProjectionMaterialsPayload::data,
                        ProjectionMaterialsPayload::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 在 FZYExtension.onInitialize() 里调用一次。 */
    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(ProjectionMaterialsPayload.TYPE, ProjectionMaterialsPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ProjectionMaterialsPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MaterialPreprocessor.setRequirements(player, parse(payload.data()));
        });
    }

    /** 供 Litematica 反射调用：客户端把材料清单字符串发给服务端。 */
    public static void sendFromClient(String data) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) {
            return;
        }
        ClientPlayNetworking.send(new ProjectionMaterialsPayload(data));
    }

    public static Map<String, Long> parse(String data) {
        Map<String, Long> map = new HashMap<>();
        if (data == null || data.isBlank()) {
            return map;
        }
        for (String part : data.split(";")) {
            int i = part.lastIndexOf(':');
            if (i <= 0 || i >= part.length() - 1) {
                continue;
            }
            try {
                map.put(part.substring(0, i), Long.parseLong(part.substring(i + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }
}
