package io.mockx.service.service.protocol.radius;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.AbstractProtocolServer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.BindException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import io.mockx.service.service.protocol.radius.RadiusProtocol;

import io.mockx.service.service.protocol.radius.RadiusRequestHandler;

public class RadiusProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(RadiusProtocolServer.class);

    public static final String DEFAULT_SHARED_SECRET = "testing123";

    private DatagramSocket socket;
    private Thread worker;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public RadiusProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public void start() throws Exception {
        String host = StringUtils.isBlank(server.getHost()) ? "0.0.0.0" : server.getHost().trim();
        RadiusRequestHandler handler = new RadiusRequestHandler(endpointRegistry, server.getId(),
                requestLogSink, responseResolver, DEFAULT_SHARED_SECRET);
        try {
            socket = new DatagramSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new java.net.InetSocketAddress(InetAddress.getByName(host), server.getPort()));
        } catch (Exception e) {
            throw new BindException("RADIUS port bind failed: " + server.getPort());
        }
        running.set(true);
        worker = new Thread(() -> serve(handler), "radius-server-" + server.getId());
        worker.setDaemon(true);
        worker.start();
        log.info("RADIUS server started: id={} port={} secret=***", server.getId(), server.getPort());
    }

    @Override
    public void stop() {
        running.set(false);
        if (socket != null) {
            socket.close();
            socket = null;
        }
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        log.info("RADIUS server stopped: id={}", server.getId());
    }

    private void serve(RadiusRequestHandler handler) {
        byte[] buffer = new byte[RadiusProtocol.MAX_PACKET_LENGTH];
        while (running.get()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                byte[] response = handler.handleRequest(packet);
                if (response != null) {
                    socket.send(new DatagramPacket(response, response.length,
                            packet.getAddress(), packet.getPort()));
                }
            } catch (Exception e) {
                if (running.get()) {
                    log.warn("RADIUS processing error: id={}", server.getId(), e);
                }
            }
        }
    }
}
