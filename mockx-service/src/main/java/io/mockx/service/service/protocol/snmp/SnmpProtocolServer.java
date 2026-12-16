package io.mockx.service.service.protocol.snmp;

import java.net.BindException;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.AbstractProtocolServer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.Snmp;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;
import io.mockx.service.service.protocol.snmp.SnmpCommandResponder;


public class SnmpProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(SnmpProtocolServer.class);

    private Snmp snmp;

    public SnmpProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public void start() throws Exception {
        String host = server.getHost();
        String bindHost = StringUtils.isBlank(host) ? "0.0.0.0" : host.trim();
        UdpAddress address = new UdpAddress(bindHost + "/" + server.getPort());
        DefaultUdpTransportMapping transport;
        try {
            transport = new DefaultUdpTransportMapping(address);
        } catch (IOException e) {
            throw new BindException("SNMP port bind failed: " + server.getPort());
        }
        Snmp s = new Snmp(transport);
        s.addCommandResponder(new SnmpCommandResponder(endpointRegistry, server.getId(), requestLogSink, responseResolver));
        try {
            transport.listen();
        } catch (IOException e) {
            s.close();
            throw new BindException("SNMP port listen failed: " + server.getPort());
        }
        snmp = s;
        log.info("SNMP agent started: id={} port={}", server.getId(), server.getPort());
    }

    @Override
    public void stop() {
        Snmp s = snmp;
        snmp = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException e) {
                log.warn("Failed to stop SNMP agent: id={}", server.getId(), e);
            }
            log.info("SNMP agent stopped: id={}", server.getId());
        }
    }
}
