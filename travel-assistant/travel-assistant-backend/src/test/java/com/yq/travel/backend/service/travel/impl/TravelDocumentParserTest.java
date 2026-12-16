package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.impl.TravelDocumentParser.InvalidDocument;
import com.yq.travel.backend.service.travel.impl.TravelDocumentParser.Part;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static com.yq.travel.backend.service.travel.impl.TravelDocumentParser.parse;
import static com.yq.travel.backend.service.travel.impl.TravelDocumentParser.split;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class TravelDocumentParserTest {

    @Test
    void markdownRetainsSourceAndNeverCutsSurrogatePairs() {
        String source = "\uFEFF# 概览\r\n" + "湘".repeat(494) + "🌳".repeat(40) + "风景\n## 交通\n乘车";
        var chunks = split(parse("md", source.getBytes(UTF_8)));
        assertEquals(List.of("概览", "概览", "交通"), chunks.stream().map(Part::locator).toList());
        assertEquals("## 交通\n乘车", chunks.get(2).text());
        assertTrue(chunks.stream().allMatch(c -> c.text().length() <= 500 && UTF_8.newEncoder().canEncode(c.text())));
        assertTrue(chunks.get(1).text().startsWith("湘".repeat(60)));
    }

    @Test
    void rejectsBinaryBadEncodingAndBlankDocuments() {
        assertThrows(InvalidDocument.class, () -> parse("txt", new byte[]{0}));
        assertThrows(InvalidDocument.class, () -> parse("md", new byte[]{(byte) 0xff}));
        assertThrows(InvalidDocument.class, () -> split(parse("txt", "  \r\n".getBytes(UTF_8))));
        assertThrows(InvalidDocument.class, () -> split(parse("md", "# 标题\n## 章节".getBytes(UTF_8))));
        assertThrows(InvalidDocument.class, () -> parse("pdf", "not pdf".getBytes(UTF_8)));
    }

    @Test
    void pdfRetainsActualPageNumberAndRejectsNoText() throws IOException {
        try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(bytes);
            assertThrows(InvalidDocument.class, () -> split(parse("pdf", bytes.toByteArray())));
            bytes.reset();
            PDPage page = new PDPage();
            doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(30, 700);
                stream.showText("Changsha guide");
                stream.endText();
            }
            doc.save(bytes);
            assertEquals(List.of(new Part("第 2 页", "Changsha guide")), split(parse("pdf", bytes.toByteArray())));
        }
    }
}
