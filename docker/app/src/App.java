import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Nimbus Freight "fleet-sync" internal service -- no framework, just the
 * JDK's own built-in HttpServer, matching this project's own "hand-roll
 * a small, honest, just-enough service" philosophy rather than pulling
 * in a dependency.
 *
 * INTENTIONALLY VULNERABLE: /sync/import deserializes an untrusted,
 * attacker-supplied Java object with no filtering at all. The "gadget"
 * is this app's own SyncTask class (see SyncTask.java) -- a deliberately
 * vulnerable application-defined class, not a brittle third-party
 * gadget chain (commons-collections etc.) that would be version-
 * sensitive and liable to break. Real-world Java deserialization bugs
 * are just as often the application's own classes as a well-known
 * library's -- this is a faithful, not a weakened, stand-in.
 */
public class App {
    static String secret;

    static String flag(int n) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(("cloudbreak-expert-k8sedge:" + n).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 5; i++) hex.append(String.format("%02x", digest[i]));
            return "HLC{" + hex + "}";
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static boolean adminAuthOk(HttpExchange ex) throws IOException {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        String expected = "Basic " + Base64.getEncoder().encodeToString(
            ("admin:" + flag(6)).getBytes(StandardCharsets.UTF_8));
        if (auth != null && auth.equals(expected)) {
            return true;
        }
        ex.getResponseHeaders().set("WWW-Authenticate", "Basic realm=\"fleet-sync admin\"");
        send(ex, 401, "auth required\n");
        return false;
    }

    static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    // sendHtml/page/STYLE_CSS are used ONLY by the plain recon pages (/
    // and /docs) -- deliberately separate from send(), which every
    // other route (/sync/import, /admin, /admin/ops) keeps using
    // completely unchanged: those routes' exact plain-text response
    // shape is load-bearing (the real player's RCE output, the stolen
    // Secret JSON, the stack trace hint) and must not become HTML.
    static void sendHtml(HttpExchange ex, int status, String bodyHtml) throws IOException {
        byte[] bytes = bodyHtml.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    static String page(String title, String bodyHtml) {
        return "<!doctype html><html><head><title>" + title + "</title>"
            + "<link rel=\"stylesheet\" href=\"/style.css\"></head><body>"
            + "<header class=\"site-header\"><div class=\"header-inner\">"
            + "<span class=\"brand\">Nimbus Freight</span><span class=\"tag\">fleet-sync internal</span>"
            + "</div></header><main>" + bodyHtml + "</main></body></html>";
    }

    // Shared "Nimbus Freight" house CSS -- the same file reused (with
    // its own per-box accent where relevant) across the other
    // Cloudbreak Pipeline boxes that have a real web page.
    static final String STYLE_CSS = """
        :root {
          --bg: #f5f6f8;
          --surface: #ffffff;
          --border: #dde1e6;
          --text: #22272e;
          --text-muted: #5c6670;
          --brand: #3a5a7a;
          --brand-dark: #2c4560;
          --ok-bg: #e5f3e8; --ok-fg: #1f7a3d;
          --warn-bg: #fdf1dc; --warn-fg: #9a6400;
          --err-bg: #fbe7e7; --err-fg: #b3261e;
          --radius: 6px;
        }
        * { box-sizing: border-box; }
        body {
          margin: 0;
          background: var(--bg);
          color: var(--text);
          font-family: system-ui, -apple-system, "Segoe UI", Helvetica, Arial, sans-serif;
          font-size: 14px;
          line-height: 1.55;
        }
        a { color: var(--brand); text-decoration: none; }
        a:hover { text-decoration: underline; }
        header.site-header { background: var(--brand); color: #fff; padding: 14px 24px; }
        header.site-header .header-inner { max-width: 860px; margin: 0 auto; display: flex; align-items: center; gap: 10px; }
        header.site-header .brand { font-weight: 700; font-size: 16px; color: #fff; }
        header.site-header .brand::before {
          content: ""; display: inline-block; width: 18px; height: 18px; margin-right: 8px;
          border-radius: 4px; background: linear-gradient(135deg, #ffffff88, #ffffff22); vertical-align: -3px;
        }
        header.site-header .tag { font-size: 12px; color: #d7e2ec; margin-left: auto; }
        main { max-width: 860px; margin: 32px auto; padding: 0 24px; }
        h1 { font-size: 22px; margin: 0 0 6px; }
        h2 { font-size: 15px; margin: 24px 0 8px; }
        .meta { color: var(--text-muted); margin: 0 0 18px; }
        .card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); padding: 16px 20px; margin-bottom: 16px; }
        table.ops-table { width: 100%; border-collapse: collapse; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; }
        table.ops-table th, table.ops-table td { text-align: left; padding: 10px 14px; border-bottom: 1px solid var(--border); font-size: 13px; }
        table.ops-table th { color: var(--text-muted); font-weight: 600; background: #f0f2f5; }
        table.ops-table tr:last-child td { border-bottom: none; }
        .pill { display: inline-block; padding: 2px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
        .pill-ok { background: var(--ok-bg); color: var(--ok-fg); }
        .pill-warn { background: var(--warn-bg); color: var(--warn-fg); }
        .pill-err { background: var(--err-bg); color: var(--err-fg); }
        code { background: #eef0f3; border-radius: 4px; padding: 2px 6px; font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 12.5px; }
        pre { background: #eef0f3; border: 1px solid var(--border); border-radius: var(--radius); padding: 12px 14px; overflow-x: auto; white-space: pre-wrap; word-break: break-word; font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 12.5px; }
        ul.file-list, ul.link-list { list-style: none; margin: 0; padding: 0; }
        ul.file-list li, ul.link-list li { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; border-bottom: 1px solid var(--border); }
        ul.file-list li:last-child, ul.link-list li:last-child { border-bottom: none; }
        .desc { color: var(--text-muted); font-size: 13px; }
        """;

    public static void main(String[] args) throws IOException {
        secret = System.getenv("CTF_SECRET");
        if (secret == null || secret.isEmpty()) {
            System.err.println("CTF_SECRET not set");
            System.exit(1);
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(5000), 0);

        server.createContext("/style.css", (HttpHandler) ex -> {
            byte[] bytes = STYLE_CSS.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/css; charset=utf-8");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });

        server.createContext("/", (HttpHandler) ex -> sendHtml(ex, 200, page("fleet-sync",
            "<h1>fleet-sync <span class=\"pill pill-ok\">internal service</span></h1>"
            + "<!-- " + flag(1) + " -->"
            + "<p class=\"meta\">See <a href=\"/docs\">the docs</a> for the API.</p>")));

        server.createContext("/docs", (HttpHandler) ex -> sendHtml(ex, 200, page("fleet-sync docs",
            "<h1>fleet-sync API (internal)</h1>"
            + "<div class=\"card\"><p><code>POST /sync/import</code> &mdash; import a serialized "
            + "SyncTask record from a depot handoff</p></div>"
            + "<!-- " + flag(2) + " -->")));

        server.createContext("/sync/import", (HttpHandler) ex -> {
            if (!"POST".equals(ex.getRequestMethod())) {
                send(ex, 405, "POST only\n");
                return;
            }
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            ex.getRequestBody().transferTo(buf);
            byte[] raw;
            try {
                raw = Base64.getDecoder().decode(buf.toByteArray());
            } catch (IllegalArgumentException e) {
                send(ex, 400, "bad base64\n");
                return;
            }
            try {
                ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(raw));
                Object obj = ois.readObject();
                send(ex, 200, "import accepted: " + obj + "\n" + SyncTask.lastCommandOutput + "\n");
            } catch (Exception e) {
                // INTENTIONALLY VULNERABLE verbose error handling (same
                // "debug mode left on" trope this project already uses
                // elsewhere, e.g. intermediate-portside's own
                // app.debug = True) -- the real class name on the
                // classpath shows up right here, which is exactly the
                // hint a real player needs to build the right gadget.
                send(ex, 500,
                    "import failed: " + e + "\n" +
                    "stack: " + java.util.Arrays.toString(e.getStackTrace()) + "\n\n" +
                    "DEBUG: SyncTask.postImportCommand runs via Runtime.exec() on deserialize -- " +
                    "whoever wrote this never scoped it down to a fixed allowlist.\n" +
                    flag(3) + "\n");
            }
        });

        // /admin and /admin/ops are gated on a Basic-Auth password that
        // is EXACTLY flag(6)'s own value -- the same value the stolen
        // ServiceAccount token unlocks by reading the real Kubernetes
        // Secret this box's spec declares (see k8s_secret_exposure in
        // the spec YAML: flag_number: 6). The orchestrator computes a
        // k8s_secret_exposure Secret's content with the exact same
        // HMAC formula this app's own flag() method uses, so comparing
        // against flag(6) directly here is correct -- no separate
        // "secret cache" file or k8s API call needed on the app's own
        // side, the two sides just happen to agree on the same value
        // by construction.
        server.createContext("/admin", (HttpHandler) ex -> {
            if (!adminAuthOk(ex)) return;
            send(ex, 200, "fleet-sync admin console\n\n" + flag(7) + "\n\nSee /admin/ops for cluster ops notes.\n");
        });

        server.createContext("/admin/ops", (HttpHandler) ex -> {
            if (!adminAuthOk(ex)) return;
            send(ex, 200, "cluster ops notes\n\n" + flag(8) + "\n");
        });

        server.setExecutor(null);
        server.start();
        System.out.println("[*] cloudbreak-expert-k8sedge fleet-sync listening on :5000");
    }
}
