package io.mockx.protocol.smpp;

import io.netty.channel.Channel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SMPP 会话注册表:连接生命周期与会话快照。
 */
public class SmppSessionManager {

    private final Map<Channel, SmppSession> sessions = new ConcurrentHashMap<>();

    public void connected(Channel channel) {
        sessions.computeIfAbsent(channel, c -> new SmppSession(c,
                String.valueOf(c.remoteAddress()), System.currentTimeMillis()));
    }

    public void bound(Channel channel) {
        SmppSession session = sessions.get(channel);
        if (session != null) {
            session.bound = true;
            session.boundAt = System.currentTimeMillis();
        }
    }

    public void bindInfo(Channel channel, String systemId, String bindType) {
        SmppSession session = sessions.get(channel);
        if (session != null) {
            session.systemId = systemId;
            session.bindType = bindType;
        }
    }

    public void disconnected(Channel channel) {
        sessions.remove(channel);
    }

    public int connectedCount() {
        return (int) sessions.keySet().stream().filter(Channel::isActive).count();
    }

    public int boundCount() {
        return (int) sessions.values().stream()
                .filter(session -> session.channel.isActive() && session.bound)
                .count();
    }

    public void clear() {
        sessions.clear();
    }

    /**
     * 活会话快照(通用 List<Map> 形状,供管理面板渲染)。
     */
    public List<Map<String, Object>> snapshot() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (SmppSession session : sessions.values()) {
            if (!session.channel.isActive()) {
                continue;
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("remote", session.remote);
            view.put("system_id", session.systemId == null ? "-" : session.systemId);
            view.put("bind_type", session.bindType == null ? "-" : session.bindType);
            view.put("state", session.bound ? "bound" : "open");
            view.put("connected_at", session.connectedAt);
            view.put("bound_at", session.boundAt);
            result.add(view);
        }
        return result;
    }

    private static final class SmppSession {
        final Channel channel;
        final String remote;
        final long connectedAt;
        volatile String systemId;
        volatile String bindType;
        volatile boolean bound;
        volatile Long boundAt;

        SmppSession(Channel channel, String remote, long connectedAt) {
            this.channel = channel;
            this.remote = remote;
            this.connectedAt = connectedAt;
        }
    }
}
