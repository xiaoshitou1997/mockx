package io.mockx.service.service.protocol.diameter.codec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


public class DiameterMessage {
    public static final int FLAG_REQUEST = 0x80;
    public static final int FLAG_PROXIABLE = 0x40;
    public static final int FLAG_ERROR = 0x20;
    public static final int FLAG_RETRANSMIT = 0x10;


    private int version = 1;
    private int flags;
    private int commandCode;
    private long applicationId;
    private long hopByHopId;
    private long endToEndId;
    private final Map<String, Object> avps = new LinkedHashMap<>();
    private final List<String> unknownAvps = new ArrayList<>();

    public boolean isRequest() {
        return (flags & DiameterMessage.FLAG_REQUEST) != 0;
    }

    public void setRequest(boolean request) {
        if (request) {
            flags |= DiameterMessage.FLAG_REQUEST;
        } else {
            flags &= ~DiameterMessage.FLAG_REQUEST;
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
