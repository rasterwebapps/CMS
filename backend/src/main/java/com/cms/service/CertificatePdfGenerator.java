package com.cms.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.cms.dto.certificate.CertificateSnapshot;
import com.cms.model.enums.CertificateType;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfCopy;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;

/**
 * Generates server-side immutable A4 Portrait PDFs for Transfer Certificate (TC) and
 * Course Completion Certificate (CCC) matching the SKS College of Nursing client templates,
 * with wet-signature whitespace and configurable Full Letterhead vs Pre-Printed Stationery mode.
 */
@Service
public class CertificatePdfGenerator {

    private static final Logger log = LoggerFactory.getLogger(CertificatePdfGenerator.class);

    private static final DateTimeFormatter SLASH_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DOT_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final float MM_TO_PT = 72f / 25.4f;

    private static final Color NAVY_INK = new Color(19, 32, 67);
    private static final Color CCC_INK = new Color(0, 32, 96);
    private static final String DEFAULT_LOGO_RESOURCE = "/certificates/default-college-logo.png";

    public byte[] generatePdf(CertificateSnapshot snapshot, String logoDataUrl) {
        if (CertificateType.TRANSFER_CERTIFICATE.name().equals(snapshot.certificateType())) {
            return generateTransferCertificate(snapshot, logoDataUrl);
        }
        if (CertificateType.COURSE_COMPLETION_CERTIFICATE.name().equals(snapshot.certificateType())) {
            return generateCourseCompletionCertificate(snapshot, logoDataUrl);
        }
        throw new IllegalArgumentException("Unsupported certificate type: " + snapshot.certificateType());
    }

    public byte[] mergePdfs(List<byte[]> pdfBytesList) {
        if (pdfBytesList == null || pdfBytesList.isEmpty()) {
            throw new IllegalArgumentException("No PDFs provided for merging");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfCopy copy = new PdfCopy(doc, out);
            doc.open();
            for (byte[] pdfBytes : pdfBytesList) {
                PdfReader reader = new PdfReader(pdfBytes);
                try {
                    int pages = reader.getNumberOfPages();
                    for (int p = 1; p <= pages; p++) {
                        copy.addPage(copy.getImportedPage(reader, p));
                    }
                } finally {
                    reader.close();
                }
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to merge certificate PDFs: " + e.getMessage(), e);
        }
    }

    private byte[] generateTransferCertificate(CertificateSnapshot s, String logoDataUrl) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            boolean prePrinted = "PRE_PRINTED_STATIONERY".equalsIgnoreCase(s.letterheadMode());
            float topMargin = prePrinted
                ? Math.max(20, s.preprintedTopMarginMm()) * MM_TO_PT
                : 28f;
            Document doc = new Document(PageSize.A4, 30f, 30f, topMargin, 30f);
            PdfWriter.getInstance(doc, out);
            doc.open();

            if (!prePrinted) {
                addLetterhead(doc, s, logoDataUrl);
            }

            // Title — Times New Roman 22pt Bold, Navy, No Underline (matches sample docx)
            Font titleFont = FontFactory.getFont(FontFactory.TIMES_BOLD, 22f, NAVY_INK);
            Paragraph title = new Paragraph("TRANSFER CERTIFICATE", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingBefore(prePrinted ? 4f : 10f);
            title.setSpacingAfter(14f);
            doc.add(title);

            // Reference Numbers Block — Times New Roman 15pt (13.5pt if long cert no to prevent line wrap)
            String tcRefText = safe(s.certificateNumber());
            float refFontSize = tcRefText.length() > 36 ? 13.5f : 15f;
            Font refFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, refFontSize, NAVY_INK);

            PdfPTable refTable = new PdfPTable(new float[]{64f, 36f});
            refTable.setWidthPercentage(100);
            refTable.setSpacingAfter(12f);

            PdfPCell leftRef = borderlessCell(
                new Phrase(tcRefText, refFont),
                Element.ALIGN_LEFT);
            leftRef.setPaddingLeft(0f);
            leftRef.setPaddingBottom(5f);
            refTable.addCell(leftRef);

            PdfPCell rightRef = borderlessCell(
                new Phrase("Register No: " + safe(s.universityRegistrationNumber()), refFont),
                Element.ALIGN_RIGHT);
            rightRef.setPaddingRight(0f);
            rightRef.setPaddingBottom(5f);
            refTable.addCell(rightRef);

            PdfPCell rollCell = borderlessCell(
                new Phrase("Roll No: " + safe(s.rollNumber()), refFont),
                Element.ALIGN_LEFT);
            rollCell.setColspan(2);
            rollCell.setPaddingLeft(0f);
            rollCell.setPaddingBottom(4f);
            refTable.addCell(rollCell);

            doc.add(refTable);

            // 13-Row Borderless Transfer Certificate Table — Times New Roman 15pt Regular
            PdfPTable table = new PdfPTable(new float[]{46f, 3f, 51f});
            table.setWidthPercentage(100);
            table.setSpacingAfter(20f);

            Font bodyFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 15f, NAVY_INK);
            Font dobWordsFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 11.5f, NAVY_INK);

            addTcRow(table, "01. Name of the Student", upper(s.studentFullName()), bodyFont);
            addTcRow(table, "02. Father\u2019s Name", upper(s.fatherName()), bodyFont);
            addTcRow(table, "03. Mother\u2019s Name", upper(s.motherName()), bodyFont);
            addTcRow(table, "04. Gender", upper(s.gender()), bodyFont);

            addTcDobRow(table, formatSlash(s.dateOfBirth()), upper(s.dateOfBirthInWords()), bodyFont, dobWordsFont);

            String demo = upper(s.nationality()) + " / " + upper(s.religion()) + " / " + upper(s.communityCategory());
            addTcRow(table, "06. Nationality / Religion / Community", demo, bodyFont);

            // Preserve exact configured casing of courseShortName; uppercase only duration
            String courseAndDuration = safe(s.courseShortName()) + " (" + upper(s.durationInWordsUpper()) + ")";
            addTcRow(table, "07. Course Studied and Duration", courseAndDuration, bodyFont);

            addTcRow(table, "08. Date of Admission", formatSlash(s.courseStartDate()), bodyFont);
            addTcRow(table, "09. Date of Leaving", formatSlash(s.dateOfLeaving()), bodyFont);
            addTcRow(table, "10. Whether Qualified for Promotion", upper(s.promotionQualification()), bodyFont);
            addTcRow(table, "11. Reason for Leaving", upper(s.reasonForLeaving()), bodyFont);
            addTcRow(table, "12. Date of issue of Certificate", formatSlash(s.issueDate()), bodyFont);
            addTcRow(table, "13. Conduct and Character", upper(s.conductAndCharacter()), bodyFont);

            doc.add(table);

            // Wet-Signature Footer — Times New Roman 15pt Regular
            addSignatureFooter(doc, null);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate Transfer Certificate PDF: " + e.getMessage(), e);
        }
    }

    private byte[] generateCourseCompletionCertificate(CertificateSnapshot s, String logoDataUrl) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            boolean prePrinted = "PRE_PRINTED_STATIONERY".equalsIgnoreCase(s.letterheadMode());
            float topMargin = prePrinted
                ? Math.max(20, s.preprintedTopMarginMm()) * MM_TO_PT
                : 30f;
            Document doc = new Document(PageSize.A4, 36f, 36f, topMargin, 36f);
            PdfWriter.getInstance(doc, out);
            doc.open();

            if (!prePrinted) {
                addLetterhead(doc, s, logoDataUrl);
            }

            // Title — Times New Roman 24pt Bold, #002060, No Underline (matches reference sample)
            Font titleFont = FontFactory.getFont(FontFactory.TIMES_BOLD, 24f, CCC_INK);
            Paragraph title = new Paragraph("COURSE COMPLETION CERTIFICATE", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingBefore(prePrinted ? 8f : 16f);
            title.setSpacingAfter(24f);
            doc.add(title);

            // Reference Row — Times New Roman 16pt Regular (14.5pt if long cert no), #002060
            String cccRefText = safe(s.certificateNumber());
            Font refFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, cccRefText.length() > 34 ? 14.5f : 16f, CCC_INK);
            PdfPTable refTable = new PdfPTable(new float[]{62f, 38f});
            refTable.setWidthPercentage(100);
            refTable.setSpacingAfter(14f);

            PdfPCell leftRef = borderlessCell(new Phrase(safe(s.certificateNumber()), refFont), Element.ALIGN_LEFT);
            leftRef.setPaddingLeft(0f);
            leftRef.setPaddingRight(4f);
            refTable.addCell(leftRef);

            PdfPCell rightRef = borderlessCell(
                new Phrase("Register No: " + safe(s.universityRegistrationNumber()), refFont),
                Element.ALIGN_RIGHT);
            rightRef.setPaddingLeft(4f);
            rightRef.setPaddingRight(0f);
            refTable.addCell(rightRef);
            doc.add(refTable);

            // Gender-aware grammar
            String gender = s.gender() != null ? s.gender().trim().toUpperCase() : "";
            String salutation;
            String subjectVerb;
            String possessive;
            if ("MALE".equals(gender)) {
                salutation = "Mr. ";
                subjectVerb = "He has";
                possessive = "his";
            } else if ("FEMALE".equals(gender)) {
                salutation = "Ms. ";
                subjectVerb = "She has";
                possessive = "her";
            } else {
                salutation = "";
                subjectVerb = "They have";
                possessive = "their";
            }

            // Body — Times New Roman 17pt, #002060, 1.5 line spacing, justified
            Font bodyFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 17f, CCC_INK);
            Font bodyBold = FontFactory.getFont(FontFactory.TIMES_BOLD, 17f, CCC_INK);
            float bodyLeading = 28.5f;

            Paragraph p1 = new Paragraph();
            p1.setAlignment(Element.ALIGN_JUSTIFIED);
            p1.setLeading(bodyLeading);
            p1.setFirstLineIndent(48f);
            p1.setSpacingAfter(28f);

            p1.add(new Chunk("This is to certify that ", bodyFont));
            p1.add(new Chunk(salutation + upper(s.studentFullName()), bodyBold));
            p1.add(new Chunk(" had undergone ", bodyFont));
            String courseDisplay = safe(s.courseFullName());
            if (s.courseShortName() != null && !s.courseShortName().isBlank()) {
                courseDisplay = courseDisplay + " (" + s.courseShortName().trim() + ")";
            }
            p1.add(new Chunk(courseDisplay, bodyFont));
            p1.add(new Chunk(" programme for the period of ", bodyFont));
            p1.add(new Chunk(safe(s.durationInWordsLower()), bodyFont));
            p1.add(new Chunk(" from ", bodyFont));
            p1.add(new Chunk(formatDot(s.courseStartDate()) + " to " + formatDot(s.dateOfLeaving()), bodyBold));
            p1.add(new Chunk(". " + subjectVerb + " successfully completed the course conducted by ", bodyFont));
            String uni = safe(s.affiliatingUniversity()).trim();
            if (!uni.endsWith(".")) {
                uni = uni + ".";
            }
            p1.add(new Chunk(uni, bodyFont));
            doc.add(p1);

            Paragraph p2 = new Paragraph();
            p2.setAlignment(Element.ALIGN_JUSTIFIED);
            p2.setLeading(bodyLeading);
            p2.setFirstLineIndent(0f);
            p2.setSpacingAfter(0f);
            p2.add(new Chunk(
                "During this period " + possessive + " conduct and character were found to be "
                    + safe(s.conductAndCharacter()).toLowerCase() + ".",
                bodyFont));
            doc.add(p2);

            // Footer — Date + Principal on line 1, College Seal directly below Date
            addCccSignatureFooter(doc, formatSlash(s.issueDate()));

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate Course Completion Certificate PDF: " + e.getMessage(), e);
        }
    }

    private void addLetterhead(Document doc, CertificateSnapshot s, String logoDataUrl) throws DocumentException {
        Image logo = decodeLogoWithFallback(logoDataUrl);

        PdfPTable headerTable = logo != null
            ? new PdfPTable(new float[]{22f, 78f})
            : new PdfPTable(new float[]{100f});
        headerTable.setWidthPercentage(100);
        headerTable.setSpacingAfter(4f);

        if (logo != null) {
            logo.scaleToFit(108f, 108f);
            PdfPCell logoCell = new PdfPCell(logo);
            logoCell.setBorder(Rectangle.NO_BORDER);
            logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            logoCell.setHorizontalAlignment(Element.ALIGN_LEFT);
            logoCell.setPaddingTop(0f);
            logoCell.setPaddingBottom(0f);
            logoCell.setPaddingLeft(0f);
            logoCell.setPaddingRight(4f);
            headerTable.addCell(logoCell);
        }

        PdfPCell textCell = new PdfPCell();
        textCell.setBorder(Rectangle.NO_BORDER);
        textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        textCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        textCell.setPaddingTop(0f);
        textCell.setPaddingBottom(0f);

        Font collegeFont = FontFactory.getFont(FontFactory.TIMES_BOLD, 25.5f, NAVY_INK);
        Font trustFont = FontFactory.getFont(FontFactory.TIMES_BOLD, 15.5f, NAVY_INK);
        Font subFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 11f, NAVY_INK);
        Font bandFont = FontFactory.getFont(FontFactory.TIMES_BOLD, 11.5f, NAVY_INK);

        addCenteredLine(textCell, upper(s.collegeName()), collegeFont, 3f);

        if (!isBlank(s.trustName())) {
            String trustLine = "Run by " + s.trustName().trim();
            if (!isBlank(s.registrationNumber())) {
                trustLine += " (Regn. No. " + s.registrationNumber().trim() + ")";
            }
            addCenteredLine(textCell, trustLine, trustFont, 3f);
        }
        if (!isBlank(s.govtApproval())) {
            addCenteredLine(textCell, s.govtApproval().trim(), subFont, 1.5f);
        }
        if (!isBlank(s.affiliatingUniversity())) {
            String aff = s.affiliatingUniversity().trim();
            if (!aff.toLowerCase().startsWith("affiliated")) {
                aff = "Affiliated with " + aff;
            }
            addCenteredLine(textCell, aff, subFont, 1.5f);
        }
        if (!isBlank(s.recognitionDetails())) {
            for (String line : s.recognitionDetails().split("\\r?\\n")) {
                if (!line.isBlank()) {
                    addCenteredLine(textCell, line.trim(), subFont, 1.5f);
                }
            }
        }

        headerTable.addCell(textCell);
        doc.add(headerTable);

        // Full-width Location & Contact band framed by top and bottom horizontal navy rules
        addHorizontalRule(doc, 4f, 4f);

        if (!isBlank(s.address())) {
            String addr = s.address().trim();
            if (!addr.toLowerCase().startsWith("location:")) {
                addr = "Location: " + addr;
            }
            Paragraph addrP = new Paragraph(addr, bandFont);
            addrP.setAlignment(Element.ALIGN_CENTER);
            addrP.setLeading(14.5f);
            addrP.setSpacingAfter(2f);
            doc.add(addrP);
        }

        StringBuilder contactLine = new StringBuilder();
        if (!isBlank(s.phone())) {
            contactLine.append("Contact: ").append(s.phone().trim());
        }
        if (!isBlank(s.email())) {
            if (!contactLine.isEmpty()) contactLine.append(" / ");
            contactLine.append("Mail: ").append(s.email().trim());
        }
        if (!isBlank(s.website())) {
            if (!contactLine.isEmpty()) contactLine.append(" / ");
            contactLine.append("Website: ").append(s.website().trim());
        }
        if (!contactLine.isEmpty()) {
            Paragraph contactP = new Paragraph(contactLine.toString(), bandFont);
            contactP.setAlignment(Element.ALIGN_CENTER);
            contactP.setLeading(14.5f);
            contactP.setSpacingAfter(4f);
            doc.add(contactP);
        }

        addHorizontalRule(doc, 0f, 6f);
    }

    private void addHorizontalRule(Document doc, float spacingBefore, float spacingAfter) throws DocumentException {
        PdfPTable rule = new PdfPTable(1);
        rule.setWidthPercentage(100);
        rule.setSpacingBefore(spacingBefore);
        rule.setSpacingAfter(spacingAfter);
        PdfPCell ruleCell = new PdfPCell(new Phrase(""));
        ruleCell.setBorder(Rectangle.BOTTOM);
        ruleCell.setBorderColorBottom(NAVY_INK);
        ruleCell.setBorderWidthBottom(1.0f);
        ruleCell.setFixedHeight(2f);
        rule.addCell(ruleCell);
        doc.add(rule);
    }

    private void addCenteredLine(PdfPCell cell, String text, Font font, float spacingAfter) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setLeading(font.getSize() + 2.5f);
        p.setSpacingAfter(spacingAfter);
        cell.addElement(p);
    }

    private void addTcRow(PdfPTable table, String label, String value, Font font) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, font));
        c1.setBorder(Rectangle.NO_BORDER);
        c1.setPaddingTop(4.5f);
        c1.setPaddingBottom(4.5f);
        c1.setPaddingLeft(0f);
        c1.setPaddingRight(4f);
        c1.setVerticalAlignment(Element.ALIGN_TOP);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(":", font));
        c2.setBorder(Rectangle.NO_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_CENTER);
        c2.setVerticalAlignment(Element.ALIGN_TOP);
        c2.setPaddingTop(4.5f);
        c2.setPaddingBottom(4.5f);
        c2.setPaddingLeft(0f);
        c2.setPaddingRight(0f);
        table.addCell(c2);

        PdfPCell c3 = new PdfPCell(new Phrase(value, font));
        c3.setBorder(Rectangle.NO_BORDER);
        c3.setPaddingTop(4.5f);
        c3.setPaddingBottom(4.5f);
        c3.setPaddingLeft(6f);
        c3.setPaddingRight(0f);
        c3.setVerticalAlignment(Element.ALIGN_TOP);
        table.addCell(c3);
    }

    private void addTcDobRow(PdfPTable table, String dobFigure, String dobWords, Font bodyFont, Font wordsFont) {
        // Line 1: 05. Date of Birth (In Figure) : dd/MM/yyyy
        PdfPCell c1a = new PdfPCell(new Phrase("05. Date of Birth (In Figure)", bodyFont));
        c1a.setBorder(Rectangle.NO_BORDER);
        c1a.setPaddingTop(4.5f);
        c1a.setPaddingBottom(1.5f);
        c1a.setPaddingLeft(0f);
        c1a.setPaddingRight(4f);
        c1a.setVerticalAlignment(Element.ALIGN_TOP);
        table.addCell(c1a);

        PdfPCell c2a = new PdfPCell(new Phrase(":", bodyFont));
        c2a.setBorder(Rectangle.NO_BORDER);
        c2a.setHorizontalAlignment(Element.ALIGN_CENTER);
        c2a.setVerticalAlignment(Element.ALIGN_TOP);
        c2a.setPaddingTop(4.5f);
        c2a.setPaddingBottom(1.5f);
        c2a.setPaddingLeft(0f);
        c2a.setPaddingRight(0f);
        table.addCell(c2a);

        PdfPCell c3a = new PdfPCell(new Phrase(dobFigure, bodyFont));
        c3a.setBorder(Rectangle.NO_BORDER);
        c3a.setPaddingTop(4.5f);
        c3a.setPaddingBottom(1.5f);
        c3a.setPaddingLeft(6f);
        c3a.setPaddingRight(0f);
        c3a.setVerticalAlignment(Element.ALIGN_TOP);
        table.addCell(c3a);

        // Line 2: indented (In words) : FOUR JUNE TWO THOUSAND FOUR
        PdfPCell c1b = new PdfPCell(new Phrase("(In words)", bodyFont));
        c1b.setBorder(Rectangle.NO_BORDER);
        c1b.setPaddingTop(1f);
        c1b.setPaddingBottom(4.5f);
        c1b.setPaddingLeft(111f);
        c1b.setPaddingRight(4f);
        c1b.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(c1b);

        PdfPCell c2b = new PdfPCell(new Phrase(":", bodyFont));
        c2b.setBorder(Rectangle.NO_BORDER);
        c2b.setHorizontalAlignment(Element.ALIGN_CENTER);
        c2b.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c2b.setPaddingTop(1f);
        c2b.setPaddingBottom(4.5f);
        c2b.setPaddingLeft(0f);
        c2b.setPaddingRight(0f);
        table.addCell(c2b);

        PdfPCell c3b = new PdfPCell(new Phrase(dobWords, wordsFont));
        c3b.setBorder(Rectangle.NO_BORDER);
        c3b.setPaddingTop(1f);
        c3b.setPaddingBottom(4.5f);
        c3b.setPaddingLeft(6f);
        c3b.setPaddingRight(0f);
        c3b.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(c3b);
    }

    private void addSignatureFooter(Document doc, String footerDate) throws DocumentException {
        Font footerFont = footerDate == null
            ? FontFactory.getFont(FontFactory.TIMES_ROMAN, 15f, NAVY_INK)
            : FontFactory.getFont(FontFactory.TIMES_BOLD, 11f, NAVY_INK);
        Font dateFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 11f, NAVY_INK);

        PdfPTable footer = new PdfPTable(new float[]{50f, 50f});
        footer.setWidthPercentage(100);
        footer.setSpacingBefore(footerDate == null ? 36f : 36f);

        if (footerDate != null) {
            Phrase datePhrase = new Phrase();
            datePhrase.add(new Chunk("Date: ", footerFont));
            datePhrase.add(new Chunk(footerDate, dateFont));
            PdfPCell dateCell = borderlessCell(datePhrase, Element.ALIGN_LEFT);
            dateCell.setColspan(2);
            dateCell.setPaddingBottom(32f);
            footer.addCell(dateCell);
        }

        PdfPCell sealCell = borderlessCell(new Phrase("College Seal:", footerFont), Element.ALIGN_LEFT);
        sealCell.setPaddingLeft(0f);
        sealCell.setPaddingTop(18f);
        footer.addCell(sealCell);

        PdfPCell principalCell = borderlessCell(new Phrase("Principal", footerFont), Element.ALIGN_RIGHT);
        principalCell.setPaddingRight(0f);
        principalCell.setPaddingTop(18f);
        footer.addCell(principalCell);

        doc.add(footer);
    }

    private void addCccSignatureFooter(Document doc, String footerDate) throws DocumentException {
        Font footerFont = FontFactory.getFont(FontFactory.TIMES_ROMAN, 16f, CCC_INK);

        PdfPTable footer = new PdfPTable(new float[]{50f, 50f});
        footer.setWidthPercentage(100);
        footer.setSpacingBefore(84f);

        PdfPCell dateCell = borderlessCell(new Phrase("Date: " + safe(footerDate), footerFont), Element.ALIGN_LEFT);
        dateCell.setPaddingLeft(0f);
        dateCell.setPaddingBottom(4f);
        footer.addCell(dateCell);

        PdfPCell principalCell = borderlessCell(new Phrase("Principal", footerFont), Element.ALIGN_RIGHT);
        principalCell.setPaddingRight(28f);
        principalCell.setPaddingBottom(4f);
        footer.addCell(principalCell);

        PdfPCell sealCell = borderlessCell(new Phrase("College Seal:", footerFont), Element.ALIGN_LEFT);
        sealCell.setPaddingLeft(0f);
        sealCell.setPaddingTop(2f);
        footer.addCell(sealCell);

        PdfPCell emptyRight = borderlessCell(new Phrase(""), Element.ALIGN_RIGHT);
        emptyRight.setPaddingRight(0f);
        emptyRight.setPaddingTop(2f);
        footer.addCell(emptyRight);

        doc.add(footer);
    }

    private PdfPCell borderlessCell(Phrase phrase, int align) {
        PdfPCell cell = new PdfPCell(phrase);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setHorizontalAlignment(align);
        return cell;
    }

    /**
     * Decodes a configured PNG/JPEG Base64 Data URL via ImageIO, falling back to the bundled
     * default college logo PNG whenever the configured logo is absent or unsupported (e.g. SVG/WebP).
     */
    private Image decodeLogoWithFallback(String logoDataUrl) {
        Image configured = decodeLogoSafely(logoDataUrl);
        if (configured != null) {
            return configured;
        }
        try (InputStream is = CertificatePdfGenerator.class.getResourceAsStream(DEFAULT_LOGO_RESOURCE)) {
            if (is != null) {
                return Image.getInstance(is.readAllBytes());
            }
        } catch (Exception e) {
            log.warn("Could not load bundled default college logo {}: {}", DEFAULT_LOGO_RESOURCE, e.getMessage());
        }
        return null;
    }

    /**
     * Safely decodes PNG/JPEG Base64 Data URLs via ImageIO so SVG/WebP or malformed logo values
     * never crash certificate issuance.
     */
    private Image decodeLogoSafely(String logoDataUrl) {
        if (isBlank(logoDataUrl)) {
            return null;
        }
        try {
            String base64Part = logoDataUrl.trim();
            if (base64Part.startsWith("data:")) {
                int comma = base64Part.indexOf(',');
                if (comma < 0) return null;
                String meta = base64Part.substring(0, comma).toLowerCase();
                if (meta.contains("svg")) {
                    log.warn("Skipping SVG college logo in OpenPDF certificate renderer; falling back to default PNG logo.");
                    return null;
                }
                base64Part = base64Part.substring(comma + 1);
            }
            byte[] raw = Base64.getDecoder().decode(base64Part);
            BufferedImage buffered = ImageIO.read(new ByteArrayInputStream(raw));
            if (buffered == null) {
                log.warn("College logo format unsupported by ImageIO; falling back to default PNG logo.");
                return null;
            }
            try (ByteArrayOutputStream pngOut = new ByteArrayOutputStream()) {
                ImageIO.write(buffered, "png", pngOut);
                return Image.getInstance(pngOut.toByteArray());
            }
        } catch (Exception e) {
            log.warn("Could not decode college logo for certificate PDF: {}", e.getMessage());
            return null;
        }
    }

    private static String formatSlash(LocalDate date) {
        return date == null ? "" : date.format(SLASH_FMT);
    }

    private static String formatDot(LocalDate date) {
        return date == null ? "" : date.format(DOT_FMT);
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String upper(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
