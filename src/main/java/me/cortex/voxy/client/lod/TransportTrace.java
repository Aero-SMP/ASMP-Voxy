package me.cortex.voxy.client.lod;

import java.net.DatagramSocket;
import java.net.SocketException;

/** Replaced by the transport debug artifact. The ordinary client retains its existing socket. */
final class TransportTrace {
    private TransportTrace() {}
    static DatagramSocket socket() throws SocketException { return ClientLodDebug.quicSocket(); }
    static void event(String phase, Throwable failure) {}
    static void section() {}
    static String notice() { return null; }
}
