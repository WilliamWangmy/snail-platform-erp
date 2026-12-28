package com.snail.platform.framework.excel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 测试专用的最小 xlsx 构造器：按 OOXML 约定手写工作簿，用于覆盖 FastExcel 无法通过公开写 API 产生的
 * 公式单元格、缓存缺失、错误字面量、1904 日期系统、坏表头等场景，避免测试依赖其他引擎。
 */
final class XlsxTestSupport {

    /** 禁止实例化工具类。 */
    private XlsxTestSupport() {
    }

    /** 单元格种类：普通值、公式、错误字面量；TYPE 决定写入 XML 的方式。 */
    enum Kind {
        /** 共享字符串。 */
        TEXT,
        /** 数值。 */
        NUMBER,
        /** 日期样式的数值。 */
        DATE,
        /** 布尔值。 */
        BOOL,
        /** 错误字面量（t="e"）。 */
        ERROR,
        /** 带数值缓存的公式。 */
        FORMULA_NUMBER,
        /** 带字符串缓存的公式。 */
        FORMULA_STRING,
        /** 没有缓存值的公式。 */
        FORMULA_NO_CACHE,
        /** 缓存结果为错误字面量的公式。 */
        FORMULA_ERROR
    }

    /** 一个手写单元格：种类、原始文本、公式文本、是否公式无缓存。 */
    record Cell(Kind kind, String value, String formula) {
    }

    /** 构造文本单元格。 */
    static Cell text(String value) {
        return new Cell(Kind.TEXT, value, null);
    }

    /** 构造数值单元格（原始十进制文本）。 */
    static Cell number(String value) {
        return new Cell(Kind.NUMBER, value, null);
    }

    /** 构造日期样式数值单元格。 */
    static Cell dateSerial(String value) {
        return new Cell(Kind.DATE, value, null);
    }

    /** 构造布尔单元格。 */
    static Cell bool(boolean value) {
        return new Cell(Kind.BOOL, value ? "1" : "0", null);
    }

    /** 构造错误字面量单元格（如 #N/A、#DIV/0!）。 */
    static Cell error(String literal) {
        return new Cell(Kind.ERROR, literal, null);
    }

    /** 构造带数值缓存的公式单元格；缓存故意可与公式结果不同，以验证框架只读取缓存而不计算。 */
    static Cell formulaNumber(String formula, String cached) {
        return new Cell(Kind.FORMULA_NUMBER, cached, formula);
    }

    /** 构造带字符串缓存的公式单元格。 */
    static Cell formulaString(String formula, String cached) {
        return new Cell(Kind.FORMULA_STRING, cached, formula);
    }

    /** 构造没有缓存值的公式单元格。 */
    static Cell formulaNoCache(String formula) {
        return new Cell(Kind.FORMULA_NO_CACHE, null, formula);
    }

    /** 构造缓存为错误字面量的公式单元格。 */
    static Cell formulaError(String formula, String cachedError) {
        return new Cell(Kind.FORMULA_ERROR, cachedError, formula);
    }

    /** 构造一整行空单元格列表（用于测试空表头或空数据行）。 */
    static List<Cell> blankRow() {
        return new ArrayList<>();
    }

    /**
     * 手写工作簿：有序工作表集合，可选 1904 日期系统；{@link #bytes()} 输出可直接被引擎读取的 zip 字节。
     */
    static final class Workbook {

        /** 按插入顺序排列的工作表：名称 → 行 → 单元格。 */
        private final Map<String, List<List<Cell>>> sheets = new LinkedHashMap<>();

        /** 是否声明 1904 日期系统。 */
        private boolean date1904;

        /** XML 部件使用的编码，默认 UTF-8。 */
        private Charset xmlCharset = StandardCharsets.UTF_8;

        /** XML 部件是否带 BOM，默认不带。 */
        private boolean xmlBom;

        /** 追加一个工作表。 */
        Workbook sheet(String name, List<List<Cell>> rows) {
            sheets.put(name, rows);
            return this;
        }

        /** 启用 1904 日期系统。 */
        Workbook date1904() {
            this.date1904 = true;
            return this;
        }

        /** 指定所有 XML 部件的编码与是否带 BOM，用于覆盖合法 UTF-16 工作簿。 */
        Workbook xmlEncoding(Charset charset, boolean withBom) {
            this.xmlCharset = charset;
            this.xmlBom = withBom;
            return this;
        }

        /** 生成 xlsx 字节。 */
        byte[] bytes() throws IOException {
            List<String> shared = new ArrayList<>();
            Map<String, Integer> sharedIndex = new LinkedHashMap<>();
            for (List<List<Cell>> rows : sheets.values()) {
                for (List<Cell> row : rows) {
                    for (Cell cell : row) {
                        if (cell.kind() == Kind.TEXT && !sharedIndex.containsKey(cell.value())) {
                            sharedIndex.put(cell.value(), shared.size());
                            shared.add(cell.value());
                        }
                    }
                }
            }
            int sheetCount = sheets.size();
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", xml(contentTypes(sheetCount)));
            entries.put("_rels/.rels", xml(rootRels()));
            entries.put("xl/workbook.xml", xml(workbook(sheetCount)));
            entries.put("xl/_rels/workbook.xml.rels", xml(workbookRels(sheetCount)));
            entries.put("xl/styles.xml", xml(styles()));
            entries.put("xl/sharedStrings.xml", xml(sharedStrings(shared)));
            int index = 1;
            for (Map.Entry<String, List<List<Cell>>> sheet : sheets.entrySet()) {
                entries.put("xl/worksheets/sheet" + index + ".xml",
                        xml(worksheet(sheet.getValue(), sharedIndex)));
                index++;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                    ZipEntry zipEntry = new ZipEntry(entry.getKey());
                    zipEntry.setTime(0L);
                    zip.putNextEntry(zipEntry);
                    zip.write(entry.getValue());
                    zip.closeEntry();
                }
            }
            return out.toByteArray();
        }

        /** XML 声明按配置编码，并按需前置 BOM。 */
        private byte[] xml(String body) {
            String document = "<?xml version=\"1.0\" encoding=\"" + xmlCharset.name()
                    + "\" standalone=\"yes\"?>" + body;
            return encodeXml(document, xmlCharset, xmlBom);
        }

        /** 内容类型清单，涵盖工作簿、样式、共享字符串与各工作表。 */
        private static String contentTypes(int sheetCount) {
            StringBuilder sb = new StringBuilder("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                    .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                    .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                    .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                    .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
                    .append("<Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml\"/>");
            for (int i = 1; i <= sheetCount; i++) {
                sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                        .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
            }
            return sb.append("</Types>").toString();
        }

        /** 包级关系：指向工作簿。 */
        private static String rootRels() {
            return "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>";
        }

        /** 工作簿主体：工作簿属性（可选 1904）与工作表清单。 */
        private String workbook(int sheetCount) {
            StringBuilder sb = new StringBuilder("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
                    .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">");
            if (date1904) {
                sb.append("<workbookPr date1904=\"1\"/>");
            }
            sb.append("<sheets>");
            int id = 1;
            for (String name : sheets.keySet()) {
                sb.append("<sheet name=\"").append(escape(name)).append("\" sheetId=\"").append(id)
                        .append("\" r:id=\"rId").append(id).append("\"/>");
                id++;
            }
            return sb.append("</sheets></workbook>").toString();
        }

        /** 工作簿关系：工作表、样式、共享字符串。 */
        private static String workbookRels(int sheetCount) {
            StringBuilder sb = new StringBuilder("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
            for (int i = 1; i <= sheetCount; i++) {
                sb.append("<Relationship Id=\"rId").append(i)
                        .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                        .append(i).append(".xml\"/>");
            }
            sb.append("<Relationship Id=\"rId").append(sheetCount + 1)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
            sb.append("<Relationship Id=\"rId").append(sheetCount + 2)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings\" Target=\"sharedStrings.xml\"/>");
            return sb.append("</Relationships>").toString();
        }

        /** 两种样式：0 为常规，1 为内置日期格式 22（m/d/yy h:mm）。 */
        private static String styles() {
            return "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                    + "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
                    + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>"
                    + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                    + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                    + "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                    + "<xf numFmtId=\"22\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs>"
                    + "</styleSheet>";
        }

        /** 共享字符串表。 */
        private static String sharedStrings(List<String> shared) {
            StringBuilder sb = new StringBuilder("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"")
                    .append(shared.size()).append("\" uniqueCount=\"").append(shared.size()).append("\">");
            for (String value : shared) {
                sb.append("<si><t xml:space=\"preserve\">").append(escape(value)).append("</t></si>");
            }
            return sb.append("</sst>").toString();
        }

        /** 工作表主体：按 1 开始的行号与列字母写单元格。 */
        private static String worksheet(List<List<Cell>> rows, Map<String, Integer> sharedIndex) {
            StringBuilder sb = new StringBuilder("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
            int rowNumber = 1;
            for (List<Cell> row : rows) {
                sb.append("<row r=\"").append(rowNumber).append("\">");
                int col = 0;
                for (Cell cell : row) {
                    sb.append(cellXml(cell, columnName(col) + rowNumber, sharedIndex));
                    col++;
                }
                sb.append("</row>");
                rowNumber++;
            }
            return sb.append("</sheetData></worksheet>").toString();
        }

        /** 按单元格种类输出 c 元素；公式带 f 与可选 v，错误字面量用 t="e"。 */
        private static String cellXml(Cell cell, String ref, Map<String, Integer> sharedIndex) {
            StringBuilder sb = new StringBuilder();
            switch (cell.kind()) {
                case TEXT -> sb.append("<c r=\"").append(ref).append("\" t=\"s\"><v>")
                        .append(sharedIndex.get(cell.value())).append("</v></c>");
                case NUMBER -> sb.append("<c r=\"").append(ref).append("\"><v>")
                        .append(escape(cell.value())).append("</v></c>");
                case DATE -> sb.append("<c r=\"").append(ref).append("\" s=\"1\"><v>")
                        .append(escape(cell.value())).append("</v></c>");
                case BOOL -> sb.append("<c r=\"").append(ref).append("\" t=\"b\"><v>")
                        .append(cell.value()).append("</v></c>");
                case ERROR -> sb.append("<c r=\"").append(ref).append("\" t=\"e\"><v>")
                        .append(escape(cell.value())).append("</v></c>");
                case FORMULA_NUMBER, FORMULA_STRING -> sb.append("<c r=\"").append(ref).append("\"")
                        .append(cell.kind() == Kind.FORMULA_STRING ? " t=\"str\"" : "")
                        .append("><f>").append(escape(cell.formula())).append("</f><v>")
                        .append(escape(cell.value())).append("</v></c>");
                case FORMULA_NO_CACHE -> sb.append("<c r=\"").append(ref).append("\"><f>")
                        .append(escape(cell.formula())).append("</f></c>");
                case FORMULA_ERROR -> sb.append("<c r=\"").append(ref).append("\" t=\"e\"><f>")
                        .append(escape(cell.formula())).append("</f><v>").append(escape(cell.value())).append("</v></c>");
                default -> throw new IllegalStateException("未知单元格种类: " + cell.kind());
            }
            return sb.toString();
        }

        /** 列序号转 Excel 列字母（0 → A）。 */
        private static String columnName(int index) {
            StringBuilder sb = new StringBuilder();
            int value = index + 1;
            while (value > 0) {
                int remainder = (value - 1) % 26;
                sb.insert(0, (char) ('A' + remainder));
                value = (value - 1) / 26;
            }
            return sb.toString();
        }

        /** 转义 XML 属性与文本中的特殊字符。 */
        private static String escape(String value) {
            StringBuilder sb = new StringBuilder(value.length());
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '&' -> sb.append("&amp;");
                    case '<' -> sb.append("&lt;");
                    case '>' -> sb.append("&gt;");
                    case '"' -> sb.append("&quot;");
                    case '\'' -> sb.append("&apos;");
                    default -> sb.append(c);
                }
            }
            return sb.toString();
        }
    }

    /**
     * 按给定条目名与内容构造 DEFLATED ZIP，用于预检阶段的宏、路径穿越、实体声明与压缩比安全用例。
     *
     * @param entries 条目名到内容的有序映射
     * @return ZIP 字节
     * @throws IOException 写出失败
     */
    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    /**
     * 按指定字符集编码 XML 文本，可为 UTF-8/UTF-16LE/UTF-16BE 前置 BOM。
     *
     * @param xml XML 文本
     * @param charset 目标字符集
     * @param withBom 是否前置 BOM
     * @return 编码后的字节
     */
    static byte[] encodeXml(String xml, Charset charset, boolean withBom) {
        byte[] content = xml.getBytes(charset);
        byte[] bom = withBom ? bomFor(charset) : new byte[0];
        if (bom.length == 0) {
            return content;
        }
        byte[] result = new byte[bom.length + content.length];
        System.arraycopy(bom, 0, result, 0, bom.length);
        System.arraycopy(content, 0, result, bom.length, content.length);
        return result;
    }

    /**
     * 返回 UTF-8/UTF-16LE/UTF-16BE 的 BOM；其他字符集不追加。
     *
     * @param charset 目标字符集
     * @return BOM 字节
     */
    private static byte[] bomFor(Charset charset) {
        if (StandardCharsets.UTF_8.equals(charset)) {
            return new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        }
        if (StandardCharsets.UTF_16LE.equals(charset)) {
            return new byte[]{(byte) 0xFF, (byte) 0xFE};
        }
        if (StandardCharsets.UTF_16BE.equals(charset)) {
            return new byte[]{(byte) 0xFE, (byte) 0xFF};
        }
        return new byte[0];
    }
}
