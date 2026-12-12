package com.hamza.mafia;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

@CapacitorPlugin(name = "WifiServer")
public class WifiServerPlugin extends Plugin {
    private LocalWsServer server;
    private final ConcurrentHashMap<String, WebSocket> clients = new ConcurrentHashMap<>();
    private volatile boolean broadcasting = false;
    private Thread broadcastThread;
    private String currentRoomCode = "";
    private String currentLocalIp = "192.168.43.1";

    @PluginMethod
    public void startServer(PluginCall call) {
        int port = call.getInt("port", 8080);
        currentRoomCode = call.getString("roomCode", "");
        try {
            if (server != null) {
                server.stop(500);
            }
            stopUdpBroadcast();
            clients.clear();
            server = new LocalWsServer(new InetSocketAddress("0.0.0.0", port));
            server.setReuseAddr(true);
            server.start();

            currentLocalIp = getLocalIpAddress();
            startUdpBroadcast(port);

            JSObject ret = new JSObject();
            ret.put("started", true);
            ret.put("port", port);
            ret.put("ip", currentLocalIp);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Failed to start local WebSocket server: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stopServer(PluginCall call) {
        try {
            stopUdpBroadcast();
            if (server != null) {
                server.stop(500);
                server = null;
            }
            clients.clear();
            call.resolve();
        } catch (Exception e) {
            call.reject("Failed to stop server: " + e.getMessage());
        }
    }

    @PluginMethod
    public void getGatewayIp(PluginCall call) {
        String gw = readWifiGatewayIp();
        JSObject ret = new JSObject();
        ret.put("ip", gw != null ? gw : "192.168.43.1");
        call.resolve(ret);
    }

    @PluginMethod
    public void discoverHost(PluginCall call) {
        String targetCode = call.getString("roomCode", "").trim().toUpperCase();
        new Thread(() -> {
            String foundIp = null;
            String foundCode = "";
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket(8888);
                socket.setReuseAddress(true);
                socket.setSoTimeout(1600);
                byte[] buf = new byte[512];
                long deadline = System.currentTimeMillis() + 1700;
                while (System.currentTimeMillis() < deadline) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);
                    String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();
                    if (msg.startsWith("HAMZA_MAFIA|")) {
                        String[] parts = msg.split("\\|");
                        String code = parts.length > 1 ? parts[1].trim().toUpperCase() : "";
                        String senderIp = packet.getAddress().getHostAddress();
                        if (targetCode.isEmpty() || targetCode.equals(code)) {
                            foundIp = senderIp;
                            foundCode = code;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (Exception ignored) {}
                }
            }

            if (foundIp == null) {
                foundIp = readWifiGatewayIp();
            }
            if (foundIp == null) {
                foundIp = "192.168.43.1";
            }

            JSObject ret = new JSObject();
            ret.put("ip", foundIp);
            ret.put("roomCode", foundCode);
            ret.put("port", 8080);
            call.resolve(ret);
        }).start();
    }

    private void startUdpBroadcast(int wsPort) {
        broadcasting = true;
        broadcastThread = new Thread(() -> {
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                socket.setBroadcast(true);
                byte[] data = ("HAMZA_MAFIA|" + currentRoomCode + "|" + currentLocalIp + "|" + wsPort)
                        .getBytes(StandardCharsets.UTF_8);
                InetAddress bcast = InetAddress.getByName("255.255.255.255");
                while (broadcasting) {
                    try {
                        DatagramPacket packet = new DatagramPacket(data, data.length, bcast, 8888);
                        socket.send(packet);
                    } catch (Exception ignored) {}
                    Thread.sleep(1000);
                }
            } catch (Exception ignored) {
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (Exception ignored) {}
                }
            }
        });
        broadcastThread.start();
    }

    private void stopUdpBroadcast() {
        broadcasting = false;
        if (broadcastThread != null) {
            broadcastThread.interrupt();
            broadcastThread = null;
        }
    }

    private String readWifiGatewayIp() {
        try {
            WifiManager wm = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                DhcpInfo dhcp = wm.getDhcpInfo();
                if (dhcp != null && dhcp.gateway != 0) {
                    int ip = dhcp.gateway;
                    return (ip & 0xFF) + "." + ((ip >> 8) & 0xFF) + "." + ((ip >> 16) & 0xFF) + "." + ((ip >> 24) & 0xFF);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getLocalIpAddress() {
        try {
            for (NetworkInterface intf : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress addr : Collections.list(intf.getInetAddresses())) {
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        String ip = addr.getHostAddress();
                        if (ip != null && (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172."))) {
                            return ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return "192.168.43.1";
    }

    private class LocalWsServer extends WebSocketServer {
        public LocalWsServer(InetSocketAddress address) {
            super(address);
        }

        @Override
        public void onOpen(WebSocket conn, ClientHandshake handshake) {
            String cid = conn.getRemoteSocketAddress().toString();
            clients.put(cid, conn);
        }

        @Override
        public void onClose(WebSocket conn, int code, String reason, boolean remote) {
            if (conn != null) {
                clients.values().removeIf(ws -> ws == conn);
            }
        }

        @Override
        public void onMessage(WebSocket conn, String message) {
            try {
                JSONObject json = new JSONObject(message);
                String type = json.optString("type", "");
                String playerId = json.optString("playerId", "");
                if (!playerId.isEmpty() && ("REGISTER".equals(type) || "JOIN_ROOM".equals(type))) {
                    clients.put(playerId, conn);
                }

                String targetId = json.optString("targetSocketId", "");
                if (!targetId.isEmpty()) {
                    WebSocket target = clients.get(targetId);
                    if (target != null && target.isOpen()) {
                        target.send(message);
                    }
                    return;
                }
            } catch (Exception ignored) {}
            broadcast(message);
        }

        @Override
        public void onError(WebSocket conn, Exception ex) {}

        @Override
        public void onStart() {}
    }
}
