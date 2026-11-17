package io.mockx.protocol.diameter.codec;

/**
 * DIAMETER 基础协议常量（RFC 6733）。
 */
public final class DiameterConstants {

    public static final int FLAG_REQUEST = 0x80;
    public static final int FLAG_PROXIABLE = 0x40;
    public static final int FLAG_ERROR = 0x20;
    public static final int FLAG_RETRANSMIT = 0x10;

    public static final int AVP_FLAG_VENDOR = 0x80;
    public static final int AVP_FLAG_MANDATORY = 0x40;

    // 基础命令
    public static final int CMD_CER = 257;  // Capabilities-Exchange
    public static final int CMD_DWR = 280;  // Device-Watchdog
    public static final int CMD_DPR = 282;  // Disconnect-Peer

    public static final int RESULT_SUCCESS = 2001;
    public static final int RESULT_COMMAND_UNSUPPORTED = 3001;
    public static final int RESULT_UNABLE_TO_DELIVER = 3002;

    private DiameterConstants() {
    }
}
