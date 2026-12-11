package br.com.gauge.wifi;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.net.*;
import android.content.*;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.util.*;
public abstract class Base extends androidx.activity.ComponentActivity {
  String[] names =
      ("Giro|Avanço C1|Correção C1|Injeção|Turbo|Turbo " +
       "solicitado|Atmosfera|Bomba alta|Rail " +
       "solicitado|Coletor|Óleo|Água|Bateria|Velocidade|Pressão óleo|Ar").split(
          "\\|");
  String[] units =
      "rpm ° ° ms bar bar mbar bar bar mbar °C °C V km/h bar °C".split(" ");
  String[] limits = ("0/8000 -20/60 -20/20 0/20 -1/3 -1/3 700/1200 0/200 " +
                     "0/200 0/150 40/120 10/16 0/240 0/10 -20/100").split(" ");
  int[] colors = {0xff50bdff, 0xff00eeee, 0xffffaf32,
                  0xff398aff, 0xff56ed82, 0xffba89ff};
  String[][] data;
  int page;
  LinearLayout box;
  ScrollView scroll;
  String status = "Edição local • Leia o Gauge antes de editar";
  boolean busy;
  String[] choices(String s) { return s.split("/"); }
  String[] row() { return data[page + 1]; }
  String read(InputStream in) throws IOException {
    try (Scanner sc = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
      return sc.hasNext() ? sc.next() : "";
    }
  }
  String pack() {
    StringBuilder b = new StringBuilder();
    for (String[] r : data)
      b.append(String.join(" ", r)).append("\n");
    return b.toString();
  }
  void load(String s) {
    load(s, true);
  }
  void loadDraft(String s) {
    load(s, false);
  }
  private void load(String s, boolean checkValues) {
    String[] lines = s.trim().split("\\n");
    if (lines.length != 11)
      throw new IllegalArgumentException();
    String[][] t = new String[11][];
    for (int i = 0; i < 11; i++) {
      t[i] = lines[i].trim().split("\\s+");
      if (i == 0) {
        // Linha G5: 7 campos (perfil antigo, sem tema), 8 (com tema),
        // 9 (com borda DTC) ou 10 (com shift em tela cheia).
        // Campos ausentes ganham os padrões: tema 0 (ciano),
        // borda DTC 0 (desligada), shift em tela cheia 1 (ligado).
        if (t[i].length == 7) {
          t[i] = Arrays.copyOf(t[i], 10);
          t[i][7] = "0";
          t[i][8] = "0";
          t[i][9] = "1";
        } else if (t[i].length == 8) {
          t[i] = Arrays.copyOf(t[i], 10);
          t[i][8] = "0";
          t[i][9] = "1";
        } else if (t[i].length == 9) {
          t[i] = Arrays.copyOf(t[i], 10);
          t[i][9] = "1";
        } else if (t[i].length != 10) {
          throw new IllegalArgumentException();
        }
      } else if (t[i].length != 23) {
        throw new IllegalArgumentException();
      }
    }
    if (!t[0][0].equals("G5"))
      throw new IllegalArgumentException();
    String[][] old = data;
    data = t;
    if (checkValues) {
      try {
        validate();
      } catch (RuntimeException e) {
        data = old;
        throw e;
      }
    }
  }
  int num(String s) { return Integer.parseInt(s); }
  float val(String s) {
    float v = Float.parseFloat(s);
    if (!(Math.abs(v) <= 99999) || !s.matches("[-+]?[0-9]*\\.?[0-9]+"))
      throw new IllegalArgumentException();
    return v;
  }
  void validate() {
    int visible = 0;
    for (int i = 0; i <= 10; i++) {
      String[] r = data[i];
      int[] max = i == 0 ? new int[] {1, 3, 1, 1, 51, 41, 3, 1, 1} : new int[] {1, 1};
      for (int j = 0; j < max.length; j++) {
        int n = num(r[j + (i == 0 ? 1 : 0)]);
        if (n < 0 || n > max[j])
          throw new IllegalArgumentException();
      }
      if (i == 0)
        continue;
      visible += num(r[0]);
      for (int k = 2; k < 23; k += 7) {
        if (val(r[k + 1]) >= val(r[k + 2]))
          throw new IllegalArgumentException();
        val(r[k + 6]);
        for (int j : new int[] {0, 3, 4, 5})
          if (num(r[k + j]) < 0 || num(r[k + j]) > (j == 0   ? 15
                                                    : j == 3 ? 5
                                                             : 2))
            throw new IllegalArgumentException();
      }
    }
    if (visible == 0)
      throw new IllegalArgumentException();
  }
  public void onCreate(Bundle b) {
    super.onCreate(b);
    try {
      loadDraft(getPreferences(0).getString("draft",
                                            read(getAssets().open("default.txt"))));
    } catch (Exception e) {
      try {
        load(read(getAssets().open("default.txt")));
      } catch (Exception x) {
        finish();
        return;
      }
    }
    page = Math.max(0, Math.min(9, getPreferences(0).getInt("page", 0)));
    show(false);
  }
  void save() {
    getPreferences(0)
        .edit()
        .putString("draft", pack())
        .putInt("page", page)
        .apply();
  }
  protected void onPause() {
    save();
    super.onPause();
  }
  abstract void show(boolean keep);
  void note(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
  protected void onActivityResult(int code, int result, Intent intent) {
    super.onActivityResult(code, result, intent);
    if (result != RESULT_OK || intent == null)
      return;
    try {
      if (code == 71) {
        try (OutputStream out = getContentResolver().openOutputStream(
                 intent.getData(), "wt")) {
          out.write(pack().getBytes("UTF-8"));
        }
        note("Perfil exportado");
      } else if (code == 72) {
        try (InputStream in =
                 getContentResolver().openInputStream(intent.getData())) {
          byte[] buf = new byte[4097];
          int n = 0, r;
          while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0)
            n += r;
          if (n > 4096)
            throw new IOException();
          load(new String(buf, 0, n, "UTF-8"));
        }
        status = "Importado no celular. Envie para aplicar.";
        show(false);
      }
    } catch (Exception e) {
      note("Arquivo inválido ou inacessível");
    }
  }
  class Dial extends View {
    float previewPercent = .6f;
    boolean triMode;
    Dial() { super(Base.this); }
    protected void onDraw(Canvas c) {
      float z = getHeight() / 240f;
      c.translate((getWidth() - getHeight()) / 2f, 0);
      c.scale(z, z);
      Paint p = new Paint(1);
      c.drawCircle(120, 120, 119, p);
      p.setTextAlign(Paint.Align.CENTER);
      p.setTypeface(Typeface.DEFAULT_BOLD);
      boolean tri = triMode;
      if (tri) {
        p.setColor(Color.DKGRAY);
        c.drawLine(120, 120, 120, 10, p);
        c.drawLine(120, 120, 26, 174, p);
        c.drawLine(120, 120, 214, 174, p);
      }
      for (int j = 0; j < 3; j++) {
        int k = 2 + j * 7, id = num(row()[k]), col = colors[num(row()[k + 3])];
        boolean big = !tri && j == 0;
        float x = tri ? new int[] {73, 167, 120}[j]
                      : new int[] {120, 77, 163}[j],
              y = tri ? new int[] {84, 84, 162}[j]
                      : new int[] {91, 167, 167}[j];
        if (big || tri) {
          float a = big ? 140 : 154 + j * 120, w = big ? 260 : 112;
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(7);
          p.setColor(Color.DKGRAY);
          c.drawArc(8, 8, 232, 232, a, w, false, p);
          p.setColor(col);
          if (row()[k + 3].equals("0")) {
            for (int i = 0; i < 60; i++) {
              float f = i / 100f;
              p.setColor(
                  Color.rgb(Math.min(255, (int)(510 * f)),
                            Math.min(255, (int)(510 * (1 - f))),
                            Math.min(255, Math.max(0, (int)(510 * (1 - f))))));
              c.drawArc(8, 8, 232, 232, a + w * f, w * .011f, false, p);
            }
          } else
            c.drawArc(8, 8, 232, 232, a, w * .6f, false, p);
          if (big) {
            p.setColor(Color.WHITE);
            p.setStrokeWidth(4);
            c.save();
            c.rotate(a + w * .6f, 120, 120);
            c.drawLine(212, 120, 232, 120, p);
            c.restore();
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(10);
            for (int t = 0; t <= 4; t++) {
              double rad = Math.toRadians(a + w * t / 4);
              try {
                c.drawText(String.format("%.1f", val(row()[k + 1]) +
                                                     (val(row()[k + 2]) -
                                                      val(row()[k + 1])) *
                                                         t / 4),
                           120 + 86 * (float)Math.cos(rad),
                           124 + 86 * (float)Math.sin(rad), p);
              } catch (Exception ignored) {
              }
            }
          }
          p.setStyle(Paint.Style.FILL);
        }
        p.setColor(Color.WHITE);
        p.setTextSize(10);
        c.drawText(new String[] {"", "Mín ", "Máx "}[num(row()[k + 4])] +
                       names[id],
                   x, y, p);
        String v = "—";
        try {
          v = String.format("%.1f",
                            (1 - previewPercent) * val(row()[k + 1]) +
                                previewPercent * val(row()[k + 2]));
        } catch (Exception ignored) {
        }
        p.setTextSize(big ? 38 : 21);
        if (p.measureText(v) > 85 && !big)
          p.setTextSize(15);
        c.drawText(v, x, y + (big ? 43 : 25), p);
        p.setColor(col);
        p.setTextSize(13);
        c.drawText(units[id], x, y + (big ? 62 : 41), p);
      }
    }
  }
}
