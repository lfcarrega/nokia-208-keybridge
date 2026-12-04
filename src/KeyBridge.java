import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import javax.microedition.io.*;
import javax.bluetooth.*;
import java.io.*;

public class KeyBridge extends MIDlet {
    OutputStream out;
    KeyCanvas canvas;
    String s1 = "Iniciando...";
    String s2 = "";

    public void startApp() {
        if (canvas == null) {
            canvas = new KeyCanvas(this);
            Display.getDisplay(this).setCurrent(canvas);
            new Thread(new Runnable() { public void run() { listen(); } }).start();
        }
    }
    public void pauseApp() {}
    public void destroyApp(boolean u) {}

    void status(String a, String b) {
        s1 = a; s2 = b;
        canvas.repaint();
    }

    void listen() {
        try {
            status("Pegando BT...", "");
            LocalDevice ld = LocalDevice.getLocalDevice();
            status("BT ok", ld.getBluetoothAddress());
            try { ld.setDiscoverable(DiscoveryAgent.GIAC); }
            catch (Exception e) { status("Sem discoverable", e.toString()); }
            status("Registrando...", "");
            StreamConnectionNotifier n = (StreamConnectionNotifier)
                Connector.open("btspp://localhost:86a1f9c0e1b84f6a9b3c2d4e5f607182;name=KeyBridge");
            status("Aguardando PC", "rode o sdptool agora");
            StreamConnection c = n.acceptAndOpen();
            out = c.openOutputStream();
            status("Conectado!", "aperta teclas");
        } catch (Throwable e) {
            status("ERRO", e.toString());
        }
    }

    void send(int key) {
        try {
            if (out != null) {
                String s = new StringBuffer().append(key).append('\n').toString();
                out.write(s.getBytes());
                out.flush();
            }
        } catch (IOException e) { out = null; }
    }
}

class KeyCanvas extends Canvas {
    KeyBridge m;
    KeyCanvas(KeyBridge m) { this.m = m; }
    protected void paint(Graphics g) {
        g.setColor(0); g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(0xFFFFFF);
        g.drawString(m.s1, 5, 5, Graphics.TOP | Graphics.LEFT);
        g.drawString(m.s2, 5, 25, Graphics.TOP | Graphics.LEFT);
    }
    protected void keyPressed(int code) { m.send(code); }
}
