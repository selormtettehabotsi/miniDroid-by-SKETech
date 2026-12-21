package com.genymobile.scrcpy.control;

import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import android.util.SparseArray;
import java.io.FileDescriptor;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Adds the PC's controllers to phones whose Linux kernel is older than 3.15. It takes the place of scrcpy's
 * class of the same name: scrcpy asks the kernel with UHID_CREATE2, which those kernels don't know, and the
 * whole session ends. This one uses the older UHID_CREATE and UHID_INPUT. miniDroid.ps1 puts it in front
 * of scrcpy's own classes for such phones only. The layouts are those of linux/uhid.h.
 */
public final class UhidManager {
    private static final int UHID_CREATE = 0, UHID_INPUT = 8;
    private static final int DATA_MAX = 4096;
    private static final short BUS_VIRTUAL = 6;

    private final SparseArray<FileDescriptor> devices = new SparseArray<>();
    private final ByteBuffer input = ByteBuffer.allocate(4 + DATA_MAX + 2).order(ByteOrder.nativeOrder());

    public UhidManager(DeviceMessageSender sender, String displayUniqueId) {}   // no messages back: rumble isn't supported

    public void open(int id, int vendorId, int productId, String name, byte[] reportDesc) throws IOException {
        FileDescriptor fd = null;
        try {
            // The kernel copies the report description from this memory while it handles the write below.
            ByteBuffer desc = ByteBuffer.allocateDirect(reportDesc.length);
            desc.put(reportDesc);
            byte[] request = createRequest(vendorId, productId, name, addressOf(desc), reportDesc.length);
            fd = Os.open("/dev/uhid", OsConstants.O_RDWR, 0);
            Os.write(fd, request, 0, request.length);
            desc.clear();   // also keeps the memory alive until here
            close(id);
            devices.put(id, fd);
        } catch (ErrnoException | ReflectiveOperationException e) {
            // Carry on without this controller, rather than ending the session.
            Log.w("miniDroid", "Could not add a controller", e);
            close(fd);
        }
    }

    public void writeInput(int id, byte[] data) throws IOException {
        FileDescriptor fd = devices.get(id);
        if (fd == null || data.length > DATA_MAX) return;
        input.putInt(0, UHID_INPUT);
        System.arraycopy(data, 0, input.array(), 4, data.length);
        input.putShort(4 + DATA_MAX, (short) data.length);
        try {
            Os.write(fd, input.array(), 0, input.capacity());
        } catch (ErrnoException e) {
            Log.w("miniDroid", "Could not send controller input", e);
        }
    }

    public void close(int id) {
        close(devices.get(id));   // closing the file removes the controller from the phone
        devices.remove(id);
    }

    public void closeAll() {
        for (int i = 0; i < devices.size(); i++) close(devices.valueAt(i));
        devices.clear();
    }

    /** struct uhid_event with a struct uhid_create_req, both packed. */
    private static byte[] createRequest(int vendorId, int productId, String name, long desc, int descSize) {
        boolean wide = Process.is64Bit();
        ByteBuffer b = ByteBuffer.allocate(4 + 128 + 64 + 64 + (wide ? 8 : 4) + 2 + 2 + 4 * 4).order(ByteOrder.nativeOrder());
        b.putInt(UHID_CREATE);
        byte[] n = (name.isEmpty() ? "miniDroid controller" : name).getBytes(StandardCharsets.UTF_8);
        b.put(n, 0, Math.min(n.length, 127));
        b.position(4 + 128 + 64 + 64);   // after name, phys and uniq
        if (wide) b.putLong(desc); else b.putInt((int) desc);
        b.putShort((short) descSize).putShort(BUS_VIRTUAL).putInt(vendorId).putInt(productId);
        return b.array();   // version and country stay 0
    }

    private static long addressOf(ByteBuffer direct) throws ReflectiveOperationException {
        Field address = Buffer.class.getDeclaredField("address");
        address.setAccessible(true);
        return address.getLong(direct);
    }

    private static void close(FileDescriptor fd) {
        try {
            if (fd != null) Os.close(fd);
        } catch (ErrnoException e) {
            Log.w("miniDroid", "Could not remove a controller", e);
        }
    }
}