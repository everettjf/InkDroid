// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Commands are fixed and the monitor lives under the app-private instance directory. */
final class Checkpoint {
    private final BufferedReader input;
    private final OutputStream output;

    private Checkpoint(LocalSocket socket) throws Exception {
        input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        output = socket.getOutputStream();
        if (!read().has("QMP")) throw new IOException("Expected QMP greeting");
        command("qmp_capabilities",null);
    }

    private JSONObject read() throws Exception {
        String line = input.readLine();
        if (line==null) throw new EOFException("Monitor closed");
        return new JSONObject(line);
    }

    private void command(String name,String line) throws Exception {
        JSONObject request = new JSONObject().put("execute",name);
        if (line!=null) request.put("arguments",new JSONObject().put("command-line",line));
        output.write((request.toString()+"\n").getBytes(StandardCharsets.UTF_8));
        output.flush();
        while (true) {
            JSONObject reply = read();
            if (reply.has("event")) continue;
            if (reply.has("error")) throw new IOException(reply.getJSONObject("error").getString("desc"));
            if (!reply.has("return")) throw new IOException("Invalid monitor response");
            if (line!=null && !reply.getString("return").trim().isEmpty())
                throw new IOException(reply.getString("return"));
            return;
        }
    }

    static void save(File home) throws Exception {
        if (home.getUsableSpace() < (2500L<<20)) throw new IOException("Free 2.5 GB before saving");
        try (LocalSocket s = new LocalSocket()) {
            s.connect(new LocalSocketAddress(new File(home,"control").getPath(),
                    LocalSocketAddress.Namespace.FILESYSTEM));
            s.setSoTimeout(120000);
            Checkpoint monitor = new Checkpoint(s);
            monitor.command("stop",null);
            try {
                monitor.command("human-monitor-command","savevm reading");
                if (!new File(home,"resume").createNewFile()) throw new IOException("Unexpected resume marker");
            } catch (Exception e) {
                monitor.command("cont",null);
                throw e;
            }
            monitor.command("quit",null);
        }
    }
}
