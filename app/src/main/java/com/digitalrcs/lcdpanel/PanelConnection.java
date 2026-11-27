package com.digitalrcs.lcdpanel;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.Context;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/** One worker owns all transactions. Android callbacks only complete pending operations. */
@SuppressLint("MissingPermission")
public final class PanelConnection implements AutoCloseable {
  public static final UUID SERVICE = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb");
  private static final UUID WRITE = UUID.fromString("0000fff2-0000-1000-8000-00805f9b34fb"),
      NOTIFY = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb"),
      CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
  private final Object lock = new Object();
  private final Protocol.Decoder decoder = new Protocol.Decoder();
  private volatile BluetoothGatt gatt;
  private BluetoothGattCharacteristic writer;
  private CompletableFuture<Integer> operation;
  private CompletableFuture<byte[]> response;
  private int expectedSeq, expectedClass, sequence = 1;
  private volatile int mtu = 23;
  private volatile boolean ready;
  private final Runnable disconnected;
  public int width = 96, height = 20, brightness = 15;
  public String identity = "";

  public PanelConnection(Runnable disconnected) {
    this.disconnected = disconnected;
  }

  public boolean isReady() {
    return ready;
  }

  private final BluetoothGattCallback callbacks =
      new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
          if (g != gatt) return;
          if (status != BluetoothGatt.GATT_SUCCESS
              || state == BluetoothProfile.STATE_DISCONNECTED) {
            fail(
                new IOException("Panel disconnected (" + status + "). Check power and reconnect."));
            disconnected.run();
          } else if (state == BluetoothProfile.STATE_CONNECTED) complete(status);
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
          if (g == gatt) complete(status);
        }

        @Override
        public void onMtuChanged(BluetoothGatt g, int value, int status) {
          if (g == gatt) {
            if (status == 0) mtu = value;
            complete(0);
          }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
          if (g == gatt) complete(status);
        }

        @Override
        public void onCharacteristicWrite(
            BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
          if (g == gatt) complete(status);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
          if (g == gatt) receive(c.getValue());
        }

        @Override
        public void onCharacteristicChanged(
            BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
          if (g == gatt) receive(value);
        }
      };

  private void complete(int status) {
    synchronized (lock) {
      if (operation != null) operation.complete(status);
    }
  }

  private void fail(Exception e) {
    ready = false;
    synchronized (lock) {
      if (operation != null) operation.completeExceptionally(e);
      if (response != null) response.completeExceptionally(e);
    }
  }

  private void receive(byte[] bytes) {
    synchronized (lock) {
      for (byte[] f : decoder.feed(bytes))
        if (response != null && Protocol.u16(f, 6) == expectedSeq && (f[9] & 255) == expectedClass)
          response.complete(f);
    }
  }

  private CompletableFuture<Integer> begin() {
    synchronized (lock) {
      operation = new CompletableFuture<>();
      return operation;
    }
  }

  private void await(CompletableFuture<Integer> op) throws Exception {
    int result = op.get(15, TimeUnit.SECONDS);
    if (result != 0) throw new IOException("Bluetooth operation failed (" + result + ")");
    synchronized (lock) {
      if (operation == op) operation = null;
    }
  }

  public void connect(Context context, BluetoothDevice device) throws Exception {
    close();
    mtu = 23;
    sequence = 1;
    try {
      CompletableFuture<Integer> op = begin();
      gatt = device.connectGatt(context, false, callbacks, BluetoothDevice.TRANSPORT_LE);
      if (gatt == null) throw new IOException("Unable to open Bluetooth device");
      await(op);
      op = begin();
      if (!gatt.discoverServices()) throw new IOException("Service discovery could not start");
      await(op);
      BluetoothGattService service = gatt.getService(SERVICE);
      if (service == null)
        throw new IOException("This device does not expose the compatible panel service");
      writer = service.getCharacteristic(WRITE);
      BluetoothGattCharacteristic notify = service.getCharacteristic(NOTIFY);
      if (writer == null
          || notify == null
          || (writer.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) == 0
          || (notify.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0)
        throw new IOException("Unsupported panel Bluetooth interface");
      op = begin();
      if (gatt.requestMtu(185)) await(op);
      else {
        synchronized (lock) {
          operation = null;
        }
      }
      if (!gatt.setCharacteristicNotification(notify, true))
        throw new IOException("Unable to subscribe to responses");
      BluetoothGattDescriptor descriptor = notify.getDescriptor(CCCD);
      if (descriptor == null) throw new IOException("Panel response descriptor is missing");
      descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
      op = begin();
      if (!gatt.writeDescriptor(descriptor)) throw new IOException("Unable to enable responses");
      await(op);
      ready = true;
      byte[] size = query(27);
      if (size.length < 5) throw new IOException("Invalid panel dimensions");
      int w = Protocol.u16(size, 1), h = Protocol.u16(size, 3);
      if (w < 1 || w > 512 || h < 1 || h > 512)
        throw new IOException("Unsupported panel dimensions: " + w + " × " + h);
      width = w;
      height = h;
      identity = new String(query(10), java.nio.charset.StandardCharsets.US_ASCII);
      byte[] light = query(6);
      brightness = light.length > 1 ? light[1] & 255 : 15;
    } catch (Exception e) {
      close();
      throw e;
    }
  }

  public byte[] send(byte[] payload, int cls) throws Exception {
    if (!ready) throw new IOException("Connect to a panel first");
    int seq = sequence++;
    if (sequence > 65535) sequence = 1;
    byte[] frame = Protocol.frame(seq, cls, payload);
    CompletableFuture<byte[]> reply = new CompletableFuture<>();
    synchronized (lock) {
      expectedSeq = seq;
      expectedClass = cls | 128;
      response = reply;
      decoder.clear();
    }
    try {
      int chunk = Math.max(20, Math.min(180, mtu - 3));
      for (int p = 0; p < frame.length; p += chunk) {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        CompletableFuture<Integer> op = begin();
        writer.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        writer.setValue(Arrays.copyOfRange(frame, p, Math.min(frame.length, p + chunk)));
        BluetoothGatt current = gatt;
        if (current == null || !current.writeCharacteristic(writer))
          throw new IOException("Bluetooth write could not start");
        await(op);
        Thread.sleep(12);
      }
      byte[] answer = reply.get(6, TimeUnit.SECONDS);
      if (cls != 3 && (answer.length < 11 + ((answer[8] & 128) != 0 ? 2 : 0) || answer[10] != 0))
        throw new IOException("Panel rejected the command");
      return answer;
    } catch (Exception e) {
      close();
      throw e;
    } finally {
      synchronized (lock) {
        response = null;
      }
    }
  }

  public void command(byte[] p) throws Exception {
    send(p, 2);
  }

  public byte[] query(int tag) throws Exception {
    byte[] f = send(Protocol.tlv(tag), 3);
    int tail = (f[8] & 128) != 0 ? 2 : 0;
    for (Protocol.Field field : Protocol.fields(Arrays.copyOfRange(f, 10, f.length - tail)))
      if (field.tag == tag) return field.value;
    throw new IOException("Missing panel response field " + tag);
  }

  public void upload(List<byte[]> packets, IntConsumer progress) throws Exception {
    for (int i = 0; i < packets.size(); i++) {
      command(packets.get(i));
      progress.accept((i + 1) * 100 / packets.size());
    }
  }

  @Override
  public void close() {
    fail(new IOException("Connection closed"));
    BluetoothGatt old = gatt;
    gatt = null;
    writer = null;
    if (old != null) {
      try {
        old.disconnect();
      } catch (SecurityException ignored) {
      }
      old.close();
    }
    synchronized (lock) {
      decoder.clear();
    }
  }
}
