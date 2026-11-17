package de.pfotenfreunde.tex;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/** Winziger HTTP-Server, der nur das Ressourcenpaket ausliefert. */
public final class PackServer {

    public static final String PATH = "/pfotenfreunde.zip";

    private final HttpServer server;

    public PackServer(String bind, int port, PackBuilder.Pack pack, Logger logger) throws IOException {
        InetSocketAddress address = bind == null || bind.isBlank() ? new InetSocketAddress(port) : new InetSocketAddress(bind, port);
        server = HttpServer.create(address, 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                if (!exchange.getRequestURI().getPath().equals(PATH)) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                exchange.getResponseHeaders().add("Content-Type", "application/zip");
                exchange.getResponseHeaders().add("Cache-Control", "no-cache");
                exchange.sendResponseHeaders(200, pack.data().length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(pack.data());
                }
            } catch (IOException e) {
                logger.fine("Ressourcenpaket-Download abgebrochen: " + e.getMessage());
            }
        });
        server.setExecutor(Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "Pfotenfreunde-Pack");
            t.setDaemon(true);
            return t;
        }));
        server.start();
    }

    public void stop() {
        server.stop(0);
    }
}
