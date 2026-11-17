package io.mockx.protocol.diameter.codec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 解析后的 DIAMETER 消息。avps 以名称->值的形式承载（Grouped AVP 值为嵌套 Map）。
 */
public class DiameterMessage {

    private int version = 1;
    private int flags;
    private int commandCode;
    private long applicationId;
    private long hopByHopId;
    private long endToEndId;
    private final Map<String, Object> avps = new LinkedHashMap<>();
    private final List<String> unknownAvps = new ArrayList<>();

    public boolean isRequest() {
        return (flags & DiameterConstants.FLAG_REQUEST) != 0;
    }

    public void setRequest(boolean request) {
        if (request) {
            flags |= DiameterConstants.FLAG_REQUEST;
        } else {
            flags &= ~DiameterConstants.FLAG_REQUEST;
        }
    }

    public Object avp(String name) {
        return avps.get(name);
    }

    public void putAvp(String name, Object value) {
        avps.put(name, value);
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public int getFlags() {
        return flags;
    }

    public void setFlags(int flags) {
        this.flags = flags;
    }

    public int getCommandCode() {
        return commandCode;
    }

    public void setCommandCode(int commandCode) {
        this.commandCode = commandCode;
    }

    public long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(long applicationId) {
        this.applicationId = applicationId;
    }

    public long getHopByHopId() {
        return hopByHopId;
    }

    public void setHopByHopId(long hopByHopId) {
        this.hopByHopId = hopByHopId;
    }

    public long getEndToEndId() {
        return endToEndId;
    }

    public void setEndToEndId(long endToEndId) {
        this.endToEndId = endToEndId;
    }

    public Map<String, Object> getAvps() {
        return avps;
    }

    public List<String> getUnknownAvps() {
        return unknownAvps;
    }
}
