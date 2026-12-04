# KeyBridge: Nokia 208 como controle remoto Bluetooth pro PC

Transforma um Nokia 208 (Series 40) em um "teclado" Bluetooth: cada tecla apertada no celular dispara uma ação no PC (play/pause, volume, travar a tela, abrir um programa, qualquer script).

Funciona assim: um app Java (MIDlet) roda no celular, abre um serviço Bluetooth serial (SPP/RFCOMM) e manda o código de cada tecla pro PC. No PC, um script Python recebe o código e executa o comando que você mapeou.

Nenhum hack de firmware é necessário. É só um app Java comum instalado no celular.

## Ambiente testado

- **Testado em Arch Linux** (BlueZ, Python 3).
- **Debian/Ubuntu e outras distros: não testado.** Os comandos de instalação abaixo são equivalentes, mas não os rodei.
- **Windows: não testado.** Veja a seção [Windows / WSL](#windows--wsl).
- Celular: Nokia 208 (Series 40, J2ME com MIDP 2.x e JSR-82).

## O que você precisa

- Nokia 208 com o Bluetooth ligado
- Cartão **microSD** (veja a observação sobre formatação abaixo)
- Cabo **USB A x micro USB** (de dados, não só de carga)
- No PC: JDK, ProGuard, Python 3

**Arch Linux (testado):**

```bash
sudo pacman -S jdk8-openjdk proguard unzip
```

Para o `sdptool` (usado no passo 4), instale também:

```bash
sudo pacman -S bluez-deprecated-tools
```

**Debian/Ubuntu (não testado):**

```bash
sudo apt install default-jdk proguard unzip python3 bluez
```

**Sobre a versão do JDK:** o `build.sh` compila com `-source 8 -target 8` e deixa o ProGuard rebaixar as classes pro formato antigo, então funciona tanto com o JDK 8 quanto com um JDK mais novo. No meu caso o `javac` que rodou era um JDK mais novo, e o erro `Source option 1.3 is no longer supported` foi o que levou a esse ajuste. No Arch, confira qual está ativo com `archlinux-java status`.

## Bibliotecas de compilação (origem)

Para compilar é preciso ter as APIs do J2ME (CLDC, MIDP e JSR-82). Elas **não vão dentro do app**, só são usadas na compilação, porque o celular já tem as implementações.

Elas vieram do **MicroEmulator**, baixado em:
https://sourceforge.net/projects/microemulator/

Arquivos usados (ficam na pasta `libs/` deste projeto):

- `cldcapi11.jar`
- `midpapi20.jar`
- `microemu-jsr-82.jar`

Se for baixar você mesmo, eles estão na pasta `lib/` do MicroEmulator.

## Estrutura do projeto

```
keybridge/
  src/KeyBridge.java
  libs/
    cldcapi11.jar
    midpapi20.jar
    microemu-jsr-82.jar
  manifest.mf
  build.sh
  bridge.py
```

## 1. Código do celular

**src/KeyBridge.java**

```java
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
            status("Aguardando PC", "rode o bridge.py");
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
```

> Importante: o código **não usa concatenação de String com `+`**. O `javac` moderno converte isso em `StringBuilder`, que não existe no CLDC 1.1 (só `StringBuffer`) e quebra o build ou o app.

**manifest.mf**

```
MIDlet-Name: KeyBridge
MIDlet-Vendor: eu
MIDlet-Version: 1.0.0
MIDlet-1: KeyBridge,,KeyBridge
MicroEdition-Profile: MIDP-2.0
MicroEdition-Configuration: CLDC-1.1
```

## 2. Compilar

**build.sh** (`chmod +x build.sh && ./build.sh`)

```bash
#!/bin/bash
set -e
LIBS=libs/cldcapi11.jar:libs/midpapi20.jar:libs/microemu-jsr-82.jar

rm -rf build out && mkdir -p build out

# JDKs novos não aceitam mais -source 1.3, então compila como 8
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$LIBS" -d build src/KeyBridge.java

jar cfm out/raw.jar manifest.mf -C build .

# O ProGuard rebaixa as classes pro formato antigo e faz o preverify
proguard -injars out/raw.jar -outjars out/KeyBridge.jar \
  -libraryjars libs/cldcapi11.jar -libraryjars libs/midpapi20.jar -libraryjars libs/microemu-jsr-82.jar \
  -microedition -target 1.3 -dontobfuscate -dontoptimize -dontshrink \
  -keep public class KeyBridge

SIZE=$(stat -c%s out/KeyBridge.jar)
cat manifest.mf > out/KeyBridge.jad
echo "MIDlet-Jar-URL: KeyBridge.jar" >> out/KeyBridge.jad
echo "MIDlet-Jar-Size: $SIZE" >> out/KeyBridge.jad
echo "Pronto: out/KeyBridge.jar"
```

Se o ProGuard reclamar de `-target`, sua versão é antiga. Baixe a mais nova no site do ProGuard e use `java -jar proguard.jar ...` no lugar de `proguard ...`.

Teste no MicroEmulator só serve pra ver se a tela abre. O Bluetooth não funciona lá (dá `NoClassDefFoundError: javax/bluetooth/LocalDevice`), e isso é esperado. O teste real é no celular.

## 3. Passar o app pro celular

**Não consegui transferir por Bluetooth**, nem no Linux. O que funcionou foi **cartão microSD + cabo USB**:

1. **Formate o cartão em FAT32 com tabela de partição MBR**, com uma única partição primária. No meu caso:
   - criei a tabela e a partição com `fdisk` (tabela MBR/DOS, uma partição primária);
   - formatei com `mkfs.fat -F 32 /dev/sdX1`.
   - **Cuidado com o `/dev/sdX`**: confira com `lsblk` pra não formatar o disco errado.
2. **Evite cartões muito grandes.** Celulares dessa geração costumam ter problema com capacidades altas. Use um cartão pequeno (alguns GB) se tiver. Não testei o limite exato.
3. Com o cartão **dentro do celular**, conecte o cabo USB A x micro USB e escolha **Armazenamento em massa** na tela do celular.
4. No PC, confira com `lsblk`, monte (`udisksctl mount -b /dev/sdX1`) e copie:
   ```bash
   cp out/KeyBridge.jar out/KeyBridge.jad /run/media/$USER/<CARTAO>/
   sync
   udisksctl unmount -b /dev/sdX1
   ```
5. No celular, abra o **gerenciador de arquivos > cartão de memória**, selecione o `KeyBridge.jar` e instale.
6. Se atualizar o app, **desinstale a versão antiga antes**.

Ao abrir o app, ele pede permissão de Bluetooth porque o app não é assinado. Aceite.

## 4. Achar o canal Bluetooth

Pareie o celular com o PC (`bluetoothctl` ou a interface do sistema) e deixe o KeyBridge **aberto na tela "Aguardando PC"**.

O serviço do KeyBridge **não aparece** no `sdptool browse` (só lista serviços públicos). Use `records`:

```bash
sdptool records <MAC_DO_NOKIA> | grep -B4 -A12 -i keybridge
```

Anote o `Channel:` (no meu caso foi **22**, mas pode mudar). O MAC aparece na tela do app ou em `bluetoothctl devices`.

> **Se o `sdptool` não existir:** nas versões novas do BlueZ ele foi movido pra um pacote de ferramentas obsoletas.
> - **Arch:** `sudo pacman -S bluez-deprecated-tools` (testado)
> - **Outras distros:** procure pelo pacote que fornece o `sdptool` (o nome varia, algo como `bluez-deprecated` ou `bluez-compat`). Não testei.
>
> **Plano B (não testado como método principal):** o script `scan.py` abaixo tenta conectar em cada canal RFCOMM. Ele serve só pra *descobrir* o canal, e o `sdptool records` continua sendo o caminho confiável. No meu teste, ele chegou a reportar conexão num canal que não era o do KeyBridge (era um serviço do próprio Nokia), então confira se a tela do celular mudou pra "Conectado!". Como o app aceita uma única conexão, **reabra o KeyBridge no celular** depois de rodar o scan.
>
> ```python
> #!/usr/bin/env python3
> # scan.py: tenta conectar em cada canal RFCOMM
> import socket, sys
> mac = sys.argv[1]
> for ch in range(1, 31):
>     s = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM)
>     s.settimeout(5)
>     try:
>         s.connect((mac, ch))
>         print("CONECTOU no canal", ch)
>         break
>     except OSError as e:
>         print(ch, "-", e)
>     finally:
>         s.close()
> ```

## 5. Script do PC

**bridge.py**

```python
#!/usr/bin/env python3
import socket, subprocess, sys

mac, ch = sys.argv[1], int(sys.argv[2])

# tecla (código J2ME) -> comando a executar
MAP = {
    49: "xdg-open https://example.com",       # tecla 1
    50: "playerctl play-pause",                # tecla 2
    51: "playerctl next",                      # tecla 3
    35: "notify-send 'Nokia' 'apertou #'",     # tecla #
}

s = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM)
s.connect((mac, ch))
print("conectado, aperta teclas no celular...")

buf = b""
while True:
    data = s.recv(64)
    if not data:
        break
    buf += data
    while b"\n" in buf:
        line, buf = buf.split(b"\n", 1)
        try:
            code = int(line)
        except ValueError:
            continue
        print("tecla:", code)
        cmd = MAP.get(code)
        if cmd:
            subprocess.Popen(cmd, shell=True)
```

Uso:

```bash
python3 bridge.py <MAC_DO_NOKIA> <CANAL>
```

Primeiro rode só pra descobrir os códigos: aperte cada tecla e veja o `tecla: <código>`. Os números são `48-57`, `*` é `42` e `#` é `35`. Setas, softkeys e teclas verde/vermelha vêm com códigos negativos que variam, por isso vale anotar.

Ideias de ações pro `MAP`:

- `pactl set-sink-volume @DEFAULT_SINK@ +5%` / `-5%`: volume
- `playerctl play-pause`, `next`, `previous`: mídia
- `loginctl lock-session`: travar a tela
- `xdotool key ...` (X11) ou `ydotool` (Wayland): simular teclas
- qualquer script seu

> **Segurança:** o `MAP` executa comandos no seu PC com `shell=True`. Quem estiver pareado e conectado pode disparar apenas o que você mapeou, mas não mapeie nada que você não quer que seja acionado por engano.

## Limitações conhecidas

- O app aceita **uma única conexão** por vez que é aberto. Se o script cair ou o app fechar, reabra o KeyBridge no celular e rode o `bridge.py` de novo.
- O celular precisa estar com o app **aberto e na tela** pro serviço existir.
- Ordem importa: abra o app, espere "Aguardando PC", depois rode o script.

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| Tela do app mostra `ERRO` + `SecurityException` | Permissão de Bluetooth negada. Libere nas permissões do app |
| `ERRO` + `NoClassDefFoundError` | O aparelho não expõe JSR-82 pro Java |
| `KeyBridge` não aparece no `sdptool` | Use `sdptool records`, não `browse` |
| `Connection refused` | Canal errado, ou app não está em "Aguardando PC" |
| `error: cannot access StringBuilder` no build | Há concatenação de String com `+` no código; use `StringBuffer` |
| Celular não aparece como disco | Sem microSD, modo USB errado ou cabo só de carga |

## Windows / WSL

**Não testei no Windows.** Um aviso importante sobre o WSL:

- O **WSL2 não tem acesso ao Bluetooth do Windows por padrão**, e o kernel padrão dele nem tem suporte a Bluetooth. Pra usar o `bridge.py` dentro do WSL seria preciso passar um adaptador Bluetooth USB pro WSL com o [`usbipd-win`](https://github.com/dorssel/usbipd-win) **e** usar um kernel do WSL compilado com suporte a Bluetooth. É trabalhoso e eu não validei.
- **A parte de compilar** (JDK + ProGuard) funciona normalmente no WSL, porque não precisa de Bluetooth.
- Uma alternativa a explorar é rodar o `bridge.py` direto no Windows com Python 3.9+, que tem suporte nativo a sockets RFCOMM. Nesse caso as ações do `MAP` precisam ser comandos do Windows (os exemplos acima são de Linux). Também não testei.

Se for usar Windows, o caminho mais seguro é um **Linux de verdade** (dual boot, pendrive live ou outra máquina) pra parte Bluetooth.

## Mapa de teclas

![Mapa de teclas do Nokia 208](key-map.jpeg)

## Créditos

- Bibliotecas de compilação: [MicroEmulator](https://sourceforge.net/projects/microemulator/)
