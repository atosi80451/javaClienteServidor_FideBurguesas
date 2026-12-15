package fideburguesas.cliente.util;

import fideburguesas.comun.FideException;
import fideburguesas.comun.Ticket;
import fideburguesas.comun.modelo.Factura;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

/** Genera la factura física: un archivo .txt y un .pdf con el mismo desglose de pago. */
public final class GeneradorFactura {
    private static final Charset WIN = Charset.forName("windows-1252");

    private GeneradorFactura() {}

    /** Escribe FB-xxxxxx.txt y FB-xxxxxx.pdf en la carpeta facturas/ y devuelve la ruta del PDF. */
    public static Path generar(Factura f) throws FideException {
        String numero = Ticket.numero(f.getNumero());
        List<String> lineas = Ticket.plano(Ticket.secciones(f));
        try {
            Path dir = Paths.get("facturas");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(numero + ".txt"), String.join("\n", lineas) + "\n");
            return Files.write(dir.resolve(numero + ".pdf"), pdf(lineas));
        } catch (IOException e) {
            throw new FideException("No se pudo escribir la factura: " + e.getMessage(), e);
        }
    }

    private static String escapar(String linea) {
        CharsetEncoder enc = WIN.newEncoder();
        StringBuilder sb = new StringBuilder();
        for (char c : linea.toCharArray()) {
            if (!enc.canEncode(c)) c = '?';
            if (c == '\\' || c == '(' || c == ')') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

    /** PDF mínimo de una página tipo tiquete (80 mm), con fuente Courier. */
    static byte[] pdf(List<String> lineas) throws IOException {
        int tam = 9, interlineado = 12, margen = 12;
        double ancho = 240, alto = margen * 2 + lineas.size() * interlineado;
        StringBuilder c = new StringBuilder();
        c.append("BT\n/F1 ").append(tam).append(" Tf\n").append(interlineado).append(" TL\n");
        c.append(margen).append(' ').append(String.format(Locale.US, "%.1f", alto - margen - tam + 2)).append(" Td\n");
        for (String l : lineas) c.append('(').append(escapar(l)).append(") Tj T*\n");
        c.append("ET");
        byte[] flujo = c.toString().getBytes(WIN);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] pos = new int[6];
        out.write("%PDF-1.4\n".getBytes(WIN));
        String[] objetos = {
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                String.format(Locale.US, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.1f %.1f] "
                        + "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>", ancho, alto),
                "<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>"};
        for (int i = 0; i < 4; i++) {
            pos[i + 1] = out.size();
            out.write(((i + 1) + " 0 obj\n" + objetos[i] + "\nendobj\n").getBytes(WIN));
        }
        pos[5] = out.size();
        out.write(("5 0 obj\n<< /Length " + flujo.length + " >>\nstream\n").getBytes(WIN));
        out.write(flujo);
        out.write("\nendstream\nendobj\n".getBytes(WIN));
        int xref = out.size();
        StringBuilder x = new StringBuilder("xref\n0 6\n0000000000 65535 f \n");
        for (int i = 1; i <= 5; i++) x.append(String.format("%010d 00000 n \n", pos[i]));
        x.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        out.write(x.toString().getBytes(WIN));
        return out.toByteArray();
    }
}
