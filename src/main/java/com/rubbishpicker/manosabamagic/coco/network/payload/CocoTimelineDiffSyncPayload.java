package com.rubbishpicker.manosabamagic.coco.network.payload;

import java.util.ArrayList;
import java.util.List;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CocoTimelineDiffSyncPayload(String selectedSnapshotId, String currentSnapshotId, String status,
        boolean truncated, List<Entry> entries) implements CustomPacketPayload {
    public static final Type<CocoTimelineDiffSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "coco_timeline_diff_sync"));
    public static final StreamCodec<ByteBuf, CocoTimelineDiffSyncPayload> STREAM_CODEC = StreamCodec.of(
            CocoTimelineDiffSyncPayload::encode,
            CocoTimelineDiffSyncPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(ByteBuf buf, CocoTimelineDiffSyncPayload payload) {
        writeString(buf, payload.selectedSnapshotId());
        writeString(buf, payload.currentSnapshotId());
        writeString(buf, payload.status());
        buf.writeBoolean(payload.truncated());
        List<Entry> safeEntries = payload.entries() == null ? List.of() : payload.entries();
        buf.writeInt(safeEntries.size());
        for (Entry entry : safeEntries) {
            writeString(buf, entry.dimension());
            buf.writeInt(entry.x());
            buf.writeInt(entry.y());
            buf.writeInt(entry.z());
            writeString(buf, entry.kind());
            writeString(buf, entry.selectedState());
            writeString(buf, entry.currentState());
        }
    }

    private static CocoTimelineDiffSyncPayload decode(ByteBuf buf) {
        String selectedSnapshotId = readString(buf);
        String currentSnapshotId = readString(buf);
        String status = readString(buf);
        boolean truncated = buf.readBoolean();
        int size = Math.max(0, Math.min(4096, buf.readInt()));
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(
                    readString(buf),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readInt(),
                    readString(buf),
                    readString(buf),
                    readString(buf)));
        }
        return new CocoTimelineDiffSyncPayload(selectedSnapshotId, currentSnapshotId, status, truncated, entries);
    }

    private static void writeString(ByteBuf buf, String value) {
        byte[] bytes = (value == null ? "" : value).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    private static String readString(ByteBuf buf) {
        int len = Math.max(0, Math.min(32767, buf.readInt()));
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    public record Entry(String dimension, int x, int y, int z, String kind, String selectedState,
            String currentState) {
    }
}
