package com.yq.travel.backend.service.travel.impl;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 将攻略原文按章节或页分隔；切片不跨出处，也不把整份文件直接发往模型。 */
final class TravelDocumentParser {
    private static final Pattern HEADING = Pattern.compile("(?m)^#{1,6}[ \\t]+([^\\n]+)");
    private static final int LENGTH = 500;
    private static final int OVERLAP = 60;
    private static final int MAX_CHARS = 2_000_000;

    private TravelDocumentParser() {}

    record Part(String locator, String text) {}

    /** 只有本类产生的固定提示可以直接作为后台失败原因。 */
    static final class InvalidDocument extends RuntimeException {
        InvalidDocument(String reason) {
            super(reason);
        }
    }

    static List<Part> parse(String type, byte[] bytes) {
        try {
            if ("pdf".equals(type)) {
                return pdf(bytes);
            }
            if (!"txt".equals(type) && !"md".equals(type)) {
                throw new InvalidDocument("不支持的文件格式");
            }
            String text = clean(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
            if (text.indexOf('\0') >= 0) {
                throw new InvalidDocument("文件包含非文本内容，请上传 UTF-8 文本");
            }
            checkLength(text.length());
            if ("txt".equals(type)) {
                return List.of(new Part("正文", text));
            }
            List<Part> parts = new ArrayList<>();
            Matcher matcher = HEADING.matcher(text);
            int start = 0;
            int bodyStart = 0;
            String locator = "正文";
            while (matcher.find()) {
                // 连续标题之间若没有正文，不产生只含标题的检索结果。
                if (!text.substring(bodyStart, matcher.start()).isBlank()) {
                    parts.add(new Part(locator, text.substring(start, matcher.start()).strip()));
                }
                start = matcher.start();
                bodyStart = matcher.end();
                String heading = matcher.group(1).strip();
                locator = heading.substring(0, boundary(heading, Math.min(heading.length(), 200)));
            }
            if (!text.substring(bodyStart).isBlank()) {
                parts.add(new Part(locator, text.substring(start).strip()));
            }
            return parts;
        } catch (IOException ex) {
            throw new InvalidDocument("pdf".equals(type) ? "PDF 无法解析，请检查是否损坏或受密码保护"
                    : "无法解析文本，请使用 UTF-8 编码");
        }
    }

    private static List<Part> pdf(byte[] bytes) throws IOException {
        try (var doc = Loader.loadPDF(bytes)) {
            if (!doc.getCurrentAccessPermission().canExtractContent()) {
                throw new InvalidDocument("PDF 不允许提取文本");
            }
            List<Part> pages = new ArrayList<>();
            StringWriter writer = new StringWriter();
            var stripper = new PDFTextStripper() {
                private int total;

                @Override
                protected void endPage(PDPage page) throws IOException {
                    super.endPage(page);
                    String text = clean(writer.toString());
                    writer.getBuffer().setLength(0);
                    total += text.length();
                    checkLength(total);
                    if (!text.isEmpty()) {
                        pages.add(new Part("第 " + getCurrentPageNo() + " 页", text));
                    }
                }
            };
            stripper.writeText(doc, writer);
            return pages;
        }
    }

    private static String clean(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n').replace("\uFEFF", "").strip();
    }

    private static void checkLength(int chars) {
        if (chars > MAX_CHARS) {
            throw new InvalidDocument("解析后正文超过 200 万字符，请拆分后上传");
        }
    }

    static List<Part> split(List<Part> parts) {
        List<Part> chunks = new ArrayList<>();
        for (Part part : parts) {
            String text = part.text();
            for (int start = 0; start < text.length();) {
                int end = boundary(text, Math.min(start + LENGTH, text.length()));
                if (end < text.length()) {
                    // 优先在句末或换行处分段，没有合适断句点时才定长切分。
                    for (int i = end; i > start + LENGTH * 2 / 3; i--) {
                        if ("\n。！？；.!?".indexOf(text.charAt(i - 1)) >= 0) {
                            end = i;
                            break;
                        }
                    }
                }
                String content = text.substring(start, end).strip();
                if (content.codePoints().anyMatch(Character::isLetterOrDigit)) {
                    if (chunks.size() >= 6000) {
                        throw new InvalidDocument("片段过多，请拆分文档后上传");
                    }
                    chunks.add(new Part(part.locator(), content));
                }
                if (end == text.length()) {
                    break;
                }
                start = boundary(text, end - OVERLAP);
            }
        }
        if (chunks.isEmpty()) {
            throw new InvalidDocument("未提取到有效文字，请使用文本型 PDF、TXT 或 Markdown 文件");
        }
        return chunks;
    }

    private static int boundary(String text, int at) {
        return at > 0 && at < text.length() && Character.isLowSurrogate(text.charAt(at)) ? at - 1 : at;
    }
}
