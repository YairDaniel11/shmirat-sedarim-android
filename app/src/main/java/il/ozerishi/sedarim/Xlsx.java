package il.ozerishi.sedarim;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** כתיבת קובץ אקסל פשוט (xlsx), מימין לשמאל, בלי ספרייה. תא הוא String או Integer. */
final class Xlsx {
    private Xlsx() { }

    private static final String X = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private static final String NS = "http://schemas.openxmlformats.org/";

    static void write(OutputStream out, String[] names, List<List<List<Object>>> sheets) throws IOException {
        ZipOutputStream z = new ZipOutputStream(out);
        StringBuilder types = new StringBuilder(X + "<Types xmlns=\"" + NS + "package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        StringBuilder book = new StringBuilder(X + "<workbook xmlns=\"" + NS + "spreadsheetml/2006/main\" xmlns:r=\"" + NS
                + "officeDocument/2006/relationships\"><sheets>");
        StringBuilder rels = new StringBuilder(X + "<Relationships xmlns=\"" + NS + "package/2006/relationships\">");
        for (int i = 0; i < names.length; i++) {
            int n = i + 1;
            types.append("<Override PartName=\"/xl/worksheets/sheet").append(n)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
            book.append("<sheet name=\"").append(esc(names[i])).append("\" sheetId=\"").append(n).append("\" r:id=\"rId").append(n).append("\"/>");
            rels.append("<Relationship Id=\"rId").append(n).append("\" Type=\"").append(NS)
                    .append("officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet").append(n).append(".xml\"/>");
        }
        put(z, "[Content_Types].xml", types + "</Types>");
        put(z, "_rels/.rels", X + "<Relationships xmlns=\"" + NS + "package/2006/relationships\"><Relationship Id=\"rId1\" Type=\""
                + NS + "officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
        put(z, "xl/workbook.xml", book + "</sheets></workbook>");
        put(z, "xl/_rels/workbook.xml.rels", rels + "</Relationships>");
        for (int i = 0; i < names.length; i++) put(z, "xl/worksheets/sheet" + (i + 1) + ".xml", sheet(sheets.get(i)));
        z.finish();
        z.flush();
    }

    private static void put(ZipOutputStream z, String name, String s) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(s.getBytes("UTF-8"));
        z.closeEntry();
    }

    static String sheet(List<List<Object>> rows) {
        StringBuilder b = new StringBuilder(X + "<worksheet xmlns=\"" + NS + "spreadsheetml/2006/main\"><sheetViews>"
                + "<sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews><cols><col min=\"1\" max=\"20\" width=\"16\" customWidth=\"1\"/></cols><sheetData>");
        for (int r = 0; r < rows.size(); r++) {
            b.append("<row r=\"").append(r + 1).append("\">");
            List<Object> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                Object v = row.get(c);
                if (v == null || "".equals(v)) continue;
                String ref = col(c) + (r + 1);
                if (v instanceof Integer) b.append("<c r=\"").append(ref).append("\"><v>").append(v).append("</v></c>");
                else b.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(esc(v.toString())).append("</t></is></c>");
            }
            b.append("</row>");
        }
        return b.append("</sheetData></worksheet>").toString();
    }

    static String col(int n) {
        return n < 26 ? String.valueOf((char) ('A' + n)) : col(n / 26 - 1) + (char) ('A' + n % 26);
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') b.append("&amp;");
            else if (c == '<') b.append("&lt;");
            else if (c == '>') b.append("&gt;");
            else if (c == '"') b.append("&quot;");
            else if (c >= 0x20 || c == '\n' || c == '\t') b.append(c);
        }
        return b.toString();
    }
}
