package io.mockx.service.service.protocol.diameter.codec;

import io.mockx.service.entity.enums.AvpTypeEnum;

import java.util.List;
import io.mockx.service.service.protocol.diameter.codec.AvpDictionary;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;

public final class TestAvpDefinitions {

    private TestAvpDefinitions() {
    }

    public static List<AvpDictionary.Def> all() {
        return List.of(
            new AvpDictionary.Def("User-Name", 1, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("NAS-IP-Address", 4, 0L, AvpTypeEnum.ADDRESS),
            new AvpDictionary.Def("Framed-IP-Address", 8, 0L, AvpTypeEnum.OCTETSTRING),
            new AvpDictionary.Def("Called-Station-Id", 30, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Calling-Station-Id", 31, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Event-Timestamp", 55, 0L, AvpTypeEnum.TIME),
            new AvpDictionary.Def("Host-IP-Address", 257, 0L, AvpTypeEnum.ADDRESS),
            new AvpDictionary.Def("Auth-Application-Id", 258, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Acct-Application-Id", 259, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Vendor-Specific-Application-Id", 260, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Redirect-Host-Usage", 261, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Session-Id", 263, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Origin-Host", 264, 0L, AvpTypeEnum.IDENTITY),
            new AvpDictionary.Def("Supported-Vendor-Id", 265, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Vendor-Id", 266, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Firmware-Revision", 267, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Result-Code", 268, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Product-Name", 269, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Session-Binding", 270, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Disconnect-Cause", 273, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Auth-Session-State", 277, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Origin-State-Id", 278, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Failed-AVP", 279, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Error-Message", 281, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Route-Record", 282, 0L, AvpTypeEnum.IDENTITY),
            new AvpDictionary.Def("Destination-Realm", 283, 0L, AvpTypeEnum.IDENTITY),
            new AvpDictionary.Def("Re-Auth-Request-Type", 285, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Destination-Host", 293, 0L, AvpTypeEnum.IDENTITY),
            new AvpDictionary.Def("Termination-Cause", 295, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Origin-Realm", 296, 0L, AvpTypeEnum.IDENTITY),
            new AvpDictionary.Def("Experimental-Result", 297, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Experimental-Result-Code", 298, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Inband-Security-Id", 299, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("CC-Correlation-Id", 411, 0L, AvpTypeEnum.OCTETSTRING),
            new AvpDictionary.Def("CC-Input-Octets", 412, 0L, AvpTypeEnum.UNSIGNED64),
            new AvpDictionary.Def("CC-Money", 413, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("CC-Output-Octets", 414, 0L, AvpTypeEnum.UNSIGNED64),
            new AvpDictionary.Def("CC-Request-Number", 415, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("CC-Request-Type", 416, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("CC-Service-Specific-Units", 417, 0L, AvpTypeEnum.UNSIGNED64),
            new AvpDictionary.Def("CC-Session-Failover", 418, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("CC-Time", 420, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("CC-Total-Octets", 421, 0L, AvpTypeEnum.UNSIGNED64),
            new AvpDictionary.Def("Granted-Service-Unit", 431, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Rating-Group", 432, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Requested-Service-Unit", 437, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Service-Identifier", 439, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Subscription-Id", 443, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Subscription-Id-Data", 444, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Used-Service-Unit", 446, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Validity-Time", 448, 0L, AvpTypeEnum.UNSIGNED32),
            new AvpDictionary.Def("Final-Unit-Action", 449, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Subscription-Id-Type", 450, 0L, AvpTypeEnum.ENUMERATED),
            new AvpDictionary.Def("Multiple-Services-Credit-Control", 456, 0L, AvpTypeEnum.GROUPED),
            new AvpDictionary.Def("Service-Context-Id", 461, 0L, AvpTypeEnum.UTF8STRING),
            new AvpDictionary.Def("Final-Unit-Indication", 430, 0L, AvpTypeEnum.GROUPED));
    }

    public static AvpDictionary dictionary() {
        return new AvpDictionary(all());
    }

    public static DiameterCodec codec() {
        return new DiameterCodec(dictionary());
    }
}
