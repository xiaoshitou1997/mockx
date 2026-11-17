package io.mockx.protocol.ldap;

import io.netty.channel.Channel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * LDAP 会话注册表:连接与 bind 状态,供管理面板快照。
 */
public class LdapSessionManager {

    private final Map<Channel, LdapSession> sessions = new ConcurrentHashMap<>();

    public void connected(Channel channel) {
        sessions.computeIfAbsent(channel, c -> new LdapSession(String.valueOf(c.remoteAddress()),
                System.currentTimeMillis()));
    }

    public void bound(Channel channel, String bindDn) {
        LdapSession session = sessions.get(channel);
        if (session != null) {
            session.bindDn = bindDn;
            session.bound = true;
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
        for (Map.Entry<Channel, LdapSession> entry : sessions.entrySet()) {
            if (!entry.getKey().isActive()) {
                continue;
            }
            LdapSession session = entry.getValue();
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("remote", session.remote);
            view.put("bind_dn", session.bindDn == null ? "-" : session.bindDn);
            view.put("state", session.bound ? "bound" : "anonymous");
            view.put("connected_at", session.connectedAt);
            result.add(view);
        }
        return result;
    }

    private static final class LdapSession {
        final String remote;
        final long connectedAt;
        volatile String bindDn;
        volatile boolean bound;

        LdapSession(String remote, long connectedAt) {
            this.remote = remote;
            this.connectedAt = connectedAt;
        }
    }
}
