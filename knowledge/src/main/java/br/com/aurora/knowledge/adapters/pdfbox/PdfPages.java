package br.com.aurora.knowledge.adapters.pdfbox;

import br.com.aurora.knowledge.domain.Page;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * The text of each page of a PDF, with the plain PDFBox stripper.
 *
 * <p>Not the Spring AI {@code PagePdfDocumentReader}: in Spring AI 2.1.0 its layout stripper keeps only the first
 * character of a glyph, and a "ti" ligature becomes "t" ("garantia" read as "garanta"). It also pads the columns
 * with spaces (lesson 09-05).
 */
public final class PdfPages {

    private PdfPages() {}

    public static List<Page> of(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<Page> pages = new ArrayList<>();
            PDFTextStripper stripper = new PDFTextStripper();
            for (int number = 1; number <= document.getNumberOfPages(); number++) {
                stripper.setStartPage(number);
                stripper.setEndPage(number);
                pages.add(new Page(number, stripper.getText(document)));
            }
            return pages;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the PDF", e);
        }
    }
}
