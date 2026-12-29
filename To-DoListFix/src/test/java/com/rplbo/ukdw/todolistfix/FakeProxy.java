package com.rplbo.ukdw.todolistfix;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.Function;

/** Server lokal pengganti proxy: menjawab setiap permintaan dengan isi yang sama. Tidak pernah memanggil Claude. */
public final class FakeProxy implements Closeable {

    /** Header dan body setiap permintaan yang diterima. */
    public final List<String> requests = new CopyOnWriteArrayList<>();
    private final ServerSocket server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
    /** Selesai saat klien melepas koneksinya; hanya dipakai bila {@link #holdConnections} aktif. */
    public final CountDownLatch released = new CountDownLatch(1);
    /** Koneksi dibiarkan terbuka setelah menjawab, seperti server sungguhan, sampai klien melepasnya. */
    public volatile boolean holdConnections;
    private final Function<String, Reply> answers;
    private final String headers;

    /** @param status 0 untuk memutus koneksi tanpa menjawab */
    public record Reply(int status, String body) {}

    public FakeProxy(int status, String body) throws IOException { this(status, body, ""); }

    /** @param headers header tambahan, masing-masing diakhiri "\r\n" */
    public FakeProxy(int status, String body, String headers) throws IOException {
        this(request -> new Reply(status, body), headers);
    }

    /** @param answers jawaban untuk setiap permintaan, yang teksnya berisi header dan body */
    public FakeProxy(Function<String, Reply> answers, String headers) throws IOException {
        this.answers = answers;
        this.headers = headers;
        Thread worker = new Thread(this::serve, "fake-proxy");
        worker.setDaemon(true);
        worker.start();
    }

    public static FakeProxy answering(String text) throws IOException { return new FakeProxy(200, message(text)); }

    /** Isi jawaban Claude yang hanya berisi teks ini. */
    public static String message(String text) {
        return "{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\","
                + "\"content\":[{\"type\":\"text\",\"text\":\"" + text + "\"}],\"stop_reason\":\"end_turn\",\"stop_sequence\":null,"
                + "\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
    }

    public static FakeProxy failing(int status, String type) throws IOException {
        return new FakeProxy(status, "{\"type\":\"error\",\"error\":{\"type\":\"" + type + "\",\"message\":\"rincian teknis\"}}");
    }

    public String url() { return "http://127.0.0.1:" + server.getLocalPort(); }

    private void serve() {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                String request = read(new BufferedInputStream(socket.getInputStream()));
                requests.add(request);
                Reply reply = answers.apply(request);
                if (reply.status() == 0) continue;
                byte[] content = reply.body().getBytes(StandardCharsets.UTF_8);
                socket.getOutputStream().write(("HTTP/1.1 " + reply.status() + " x\r\n" + headers + "Content-Type: application/json\r\nContent-Length: "
                        + content.length + (holdConnections ? "" : "\r\nConnection: close") + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().write(content);
                socket.getOutputStream().flush();
                if (holdConnections && socket.getInputStream().read() < 0) released.countDown();
            } catch (IOException e) {
                // koneksi ditutup klien, atau server dihentikan
            }
        }
    }

    private static String read(InputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        while (text.indexOf("\r\n\r\n") < 0) text.append(next(in));
        String headers = text.toString().toLowerCase();
        if (headers.contains("transfer-encoding: chunked")) {
            while (text.indexOf("\r\n0\r\n\r\n") < 0) text.append(next(in));
        } else if (headers.contains("content-length: ")) {
            int length = Integer.parseInt(headers.split("content-length: ")[1].split("\r\n")[0].trim());
            text.append(new String(in.readNBytes(length), StandardCharsets.UTF_8));
        }
        return text.toString();
    }

    private static char next(InputStream in) throws IOException {
        int c = in.read();
        if (c < 0) throw new IOException("koneksi ditutup");
        return (char) c;
    }

    @Override
    public void close() throws IOException { server.close(); }
}
