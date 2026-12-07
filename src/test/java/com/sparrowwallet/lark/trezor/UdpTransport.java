package com.sparrowwallet.lark.trezor;

import com.sparrowwallet.lark.DeviceException;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Reaches a Trezor emulator, which takes the same 64 byte packets as USB as UDP datagrams (trezorlib transport/udp.py).
 */
public class UdpTransport implements Transport {
    private static final int PACKET_SIZE = 64;
    private static final int DEFAULT_TIMEOUT = 60000;

    private final DatagramSocket socket;

    public UdpTransport(String host, int port) throws DeviceException {
        try {
            socket = new DatagramSocket();
            socket.connect(new InetSocketAddress(host, port));
        } catch(IOException e) {
            throw new DeviceException("Cannot open UDP transport to " + host + ":" + port, e);
        }
    }

    /**
     * The emulator answers PINGPING with PONGPONG once it is listening.
     */
    public boolean ping() {
        try {
            byte[] ping = "PINGPING".getBytes(StandardCharsets.US_ASCII);
            socket.send(new DatagramPacket(ping, ping.length));
            socket.setSoTimeout(2000);
            DatagramPacket pong = new DatagramPacket(new byte[8], 8);
            socket.receive(pong);
            return "PONGPONG".equals(new String(pong.getData(), 0, pong.getLength(), StandardCharsets.US_ASCII));
        } catch(IOException e) {
            return false;
        }
    }

    @Override
    public void write(byte[] packet) throws DeviceException {
        if(packet.length != PACKET_SIZE) {
            throw new IllegalArgumentException("Packet must be exactly " + PACKET_SIZE + " bytes, got " + packet.length);
        }

        try {
            socket.send(new DatagramPacket(packet, packet.length));
        } catch(IOException e) {
            throw new DeviceException("UDP write failed", e);
        }
    }

    @Override
    public byte[] read() throws DeviceException {
        return read(DEFAULT_TIMEOUT);
    }

    @Override
    public byte[] read(int timeoutMs) throws DeviceException {
        try {
            socket.setSoTimeout(timeoutMs);
            DatagramPacket packet = new DatagramPacket(new byte[PACKET_SIZE], PACKET_SIZE);
            socket.receive(packet);
            return Arrays.copyOf(packet.getData(), packet.getLength());
        } catch(SocketTimeoutException e) {
            throw new DeviceTimeoutException("UDP read timeout after " + timeoutMs + "ms");
        } catch(IOException e) {
            throw new DeviceException("UDP read failed", e);
        }
    }

    @Override
    public void close() {
        socket.close();
    }

    @Override
    public boolean isClosed() {
        return socket.isClosed();
    }
}
