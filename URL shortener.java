import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class Shortener {
    static final Map<String, String> links = new ConcurrentHashMap<>();
    static final Map<String, Integer> clicks = new ConcurrentHashMap<>();
    static final Path FILE = Path.of("links.txt");

    public static void main(String[] args) throws IOException {
        load();
        var server = HttpServer.create(new InetSocketAddress("localhost", 8081), 0);
        server.createContext("/shorten", Shortener::shorten);
        server.createContext("/", Shortener::redirect);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("Running on http://localhost:8081");
    }

    static void shorten(HttpExchange x) throws IOException {
        String url = new String(x.getRequestBody().readAllBytes()).trim();
        if (!x.getRequestMethod().equals("POST") || !url.matches("https?://\\S+")) {
            reply(x, 400, "Send a POST with a web address");
            return;
        }
        String code;
        do {
            code = UUID.randomUUID().toString().substring(0, 6);
        } while (links.putIfAbsent(code, url) != null);
        save(code, url);
        reply(x, 200, "http://localhost:8081/" + code);
    }

    static void redirect(HttpExchange x) throws IOException {
        String code = x.getRequestURI().getPath().substring(1);
        String url = links.get(code);
        if (url == null) {
            reply(x, 404, "Link not found");
            return;
        }
        System.out.println(code + " clicks: " + clicks.merge(code, 1, Integer::sum));
        x.getResponseHeaders().set("Location", url);
        x.sendResponseHeaders(302, -1);
        x.close();
    }

    static void reply(HttpExchange x, int status, String text) throws IOException {
        byte[] body = (text + "\n").getBytes();
        x.sendResponseHeaders(status, body.length);
        x.getResponseBody().write(body);
        x.close();
    }

    static synchronized void save(String code, String url) throws IOException {
        Files.writeString(FILE, code + " " + url + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    static void load() throws IOException {
        if (!Files.exists(FILE)) return;
        for (String line : Files.readAllLines(FILE)) {
            String[] parts = line.split(" ", 2);
            links.put(parts[0], parts[1]);
        }
    }
}