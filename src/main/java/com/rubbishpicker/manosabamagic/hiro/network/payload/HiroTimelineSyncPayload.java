package com.rubbishpicker.manosabamagic.hiro.network.payload;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineNode;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineSyncPayload(
        List<HiroTimelineNode> nodes,
        String currentSnapshotId,
        String selectedRollbackSnapshotId,
        String nextSnapshotMessage,
        boolean canRewindAny,
        String statusMessage) implements CustomPacketPayload {
    public static final Type<HiroTimelineSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_sync"));

    public static final StreamCodec<ByteBuf, HiroTimelineSyncPayload> STREAM_CODEC = StreamCodec.of(
            HiroTimelineSyncPayload::encode,
            HiroTimelineSyncPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(ByteBuf buf, HiroTimelineSyncPayload payload) {
        buf.writeInt(payload.nodes().size());
        for (HiroTimelineNode node : payload.nodes()) {
            writeString(buf, node.id());
            writeString(buf, node.parentId());
            writeString(buf, node.message());
            buf.writeLong(node.createdAtMillis());
        }
        writeString(buf, payload.currentSnapshotId());
        writeString(buf, payload.selectedRollbackSnapshotId());
        writeString(buf, payload.nextSnapshotMessage());
        buf.writeBoolean(payload.canRewindAny());
        writeString(buf, payload.statusMessage());
    }

    private static HiroTimelineSyncPayload decode(ByteBuf buf) {
        int size = buf.readInt();
        List<HiroTimelineNode> nodes = new ArrayList<>(Math.max(0, size));
        for (int i = 0; i < size; i++) {
            nodes.add(new HiroTimelineNode(
                    readString(buf),
                    readString(buf),
                    readString(buf),
                    buf.readLong()));
        }
        return new HiroTimelineSyncPayload(
                nodes,
                readString(buf),
                readString(buf),
                readString(buf),
                buf.readBoolean(),
                readString(buf));
    }

    private static void writeString(ByteBuf buf, String value) {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    private static String readString(ByteBuf buf) {
        int len = buf.readInt();
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}