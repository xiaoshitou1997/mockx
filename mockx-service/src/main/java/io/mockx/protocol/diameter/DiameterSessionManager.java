package io.mockx.protocol.diameter;

import io.netty.channel.Channel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Diameter peer 注册表:连接与 CER 交换的 Origin 信息,供管理面板快照。
 */
public class DiameterSessionManager {

    private final Map<Channel, PeerSession> sessions = new ConcurrentHashMap<>();

    public void connected(Channel channel) {
        sessions.computeIfAbsent(channel, c -> new PeerSession(String.valueOf(c.remoteAddress()),
                System.currentTimeMillis()));
    }

    public void capabilities(Channel channel, String originHost, String originRealm) {
        PeerSession session = sessions.get(channel);
        if (session != null) {
            session.originHost = originHost;
            session.originRealm = originRealm;
            session.capabilitiesExchanged = true;
        }
    }

    public void disconnected(Channel channel) {
        sessions.remove(channel);
    }

    public void clear() {
        sessions.clear();
    }

    public List<Map<String, Object>> snapshot() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<Channel, PeerSession> entry : sessions.entrySet()) {
            if (!entry.getKey().isActive()) {
                continue;
            }
            PeerSession session = entry.getValue();
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("remote", session.remote);
            view.put("origin_host", session.originHost == null ? "-" : session.originHost);
            view.put("origin_realm", session.originRealm == null ? "-" : session.originRealm);
            view.put("state", session.capabilitiesExchanged ? "up" : "connecting");
            view.put("connected_at", session.connectedAt);
            result.add(view);
        }
        return result;
    }

    private static final class PeerSession {
        final String remote;
        final long connectedAt;
        volatile String originHost;
        volatile String originRealm;
        volatile boolean capabilitiesExchanged;

        PeerSession(String remote, long connectedAt) {
            this.remote = remote;
            this.connectedAt = connectedAt;
        }
    }
}
