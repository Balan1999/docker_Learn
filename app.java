import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App {

    static final int[][] LINES = {
        {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
        {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
        {0, 4, 8}, {2, 4, 6}
    };

    // Same as find_winner() in Python
    static String findWinner(List<String> board) {
        for (int[] l : LINES) {
            String a = board.get(l[0]);
            if (!a.isEmpty() && a.equals(board.get(l[1])) && a.equals(board.get(l[2]))) {
                return a;
            }
        }
        return board.contains("") ? null : "draw";
    }

    // Reads {"board":["X","","O",...]} without needing a JSON library
    static List<String> parseBoard(String json) {
        Matcher outer = Pattern.compile("\"board\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL).matcher(json);
        if (!outer.find()) return null;
        List<String> board = new ArrayList<>();
        Matcher m = Pattern.compile("\"([XO]?)\"").matcher(outer.group(1));
        while (m.find()) board.add(m.group(1));
        return board.size() == 9 ? board : null;
    }

    static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    // Same as @app.route("/")
    static void home(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            send(ex, 404, "text/plain", "Not Found");
            return;
        }
        String version = System.getProperty("java.specification.version");
        send(ex, 200, "text/html", PAGE.replace("JAVA_VERSION", version));
    }

    // Same as @app.route("/check", methods=["POST"])
    static void check(HttpExchange ex) throws IOException {
        if (!ex.getRequestMethod().equals("POST")) {
            send(ex, 405, "text/plain", "Method Not Allowed");
            return;
        }
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        List<String> board = parseBoard(body);
        if (board == null) {
            send(ex, 400, "text/plain", "Bad Request");
            return;
        }

        String result = findWinner(board);
        String message;
        if (result == null) {
            message = "null";
        } else if (result.equals("draw")) {
            message = "\"It's a draw!\"";
        } else {
            message = "\"" + result + " wins! \uD83C\uDF89\"";
        }
        send(ex, 200, "application/json",
             "{\"done\":" + (result != null) + ",\"message\":" + message + "}");
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8000"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/", App::home);
        server.createContext("/check", App::check);
        server.start();
        System.out.println("Running on http://127.0.0.1:" + port);
        System.out.println("Press CTRL+C to quit");
    }

    static final String PAGE = String.join("\n",
        "<!DOCTYPE html>",
        "<html>",
        "<head>",
        "<meta charset='utf-8'>",
        "<title>XO Game</title>",
        "<style>",
        "body { font-family: sans-serif; background: #111; color: #fff;",
        "  display: flex; flex-direction: column; align-items: center; padding-top: 40px; }",
        "#board { display: grid; grid-template-columns: repeat(3, 100px); gap: 8px; margin: 20px; }",
        ".cell { width: 100px; height: 100px; background: #222; border-radius: 12px;",
        "  font-size: 48px; display: flex; align-items: center; justify-content: center; cursor: pointer; }",
        ".cell:hover { background: #333; }",
        "button { padding: 10px 24px; font-size: 16px; border: none; border-radius: 8px; cursor: pointer; }",
        "small { color: #888; margin-top: 20px; }",
        "</style>",
        "</head>",
        "<body>",
        "<h1>XO Game</h1>",
        "<h2 id='status'>X's turn</h2>",
        "<div id='board'></div>",
        "<button onclick='reset()'>Restart</button>",
        "<small>Running on Java JAVA_VERSION</small>",
        "<script>",
        "let board, turn, over, busy;",
        "const boardEl = document.getElementById('board');",
        "const statusEl = document.getElementById('status');",
        "function reset() {",
        "  board = Array(9).fill(''); turn = 'X'; over = false; busy = false;",
        "  statusEl.textContent = \"X's turn\";",
        "  draw();",
        "}",
        "function draw() {",
        "  boardEl.innerHTML = '';",
        "  board.forEach((v, i) => {",
        "    const cell = document.createElement('div');",
        "    cell.className = 'cell';",
        "    cell.textContent = v;",
        "    cell.onclick = () => play(i);",
        "    boardEl.appendChild(cell);",
        "  });",
        "}",
        "async function play(i) {",
        "  if (over || busy || board[i]) return;",
        "  busy = true;",
        "  board[i] = turn;",
        "  draw();",
        "  const res = await fetch('/check', {",
        "    method: 'POST',",
        "    headers: { 'Content-Type': 'application/json' },",
        "    body: JSON.stringify({ board })",
        "  });",
        "  const data = await res.json();",
        "  if (data.done) {",
        "    over = true;",
        "    statusEl.textContent = data.message;",
        "  } else {",
        "    turn = turn === 'X' ? 'O' : 'X';",
        "    statusEl.textContent = turn + \"'s turn\";",
        "  }",
        "  busy = false;",
        "}",
        "reset();",
        "</script>",
        "</body>",
        "</html>");
}