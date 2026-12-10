package com.hamza.mafia;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.json.JSONObject;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

@CapacitorPlugin(name = "WifiServer")
public class WifiServerPlugin extends Plugin {
    private LocalWsServer server;
    private final ConcurrentHashMap<String, WebSocket> clients = new ConcurrentHashMap<>();

    @PluginMethod
    public void startServer(PluginCall call) {
        int port = call.getInt("port", 8080);
        try {
            if (server != null) {
                server.stop(500);
            }
            clients.clear();
            server = new LocalWsServer(new InetSocketAddress("0.0.0.0", port));
            server.setReuseAddr(true);
            server.start();

            JSObject ret = new JSObject();
            ret.put("started", true);
            ret.put("port", port);
            ret.put("ip", getLocalIpAddress());
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Failed to start local WebSocket server: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stopServer(PluginCall call) {
        try {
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
