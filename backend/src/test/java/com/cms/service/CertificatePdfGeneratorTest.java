package com.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.cms.dto.certificate.CertificateSnapshot;
import com.cms.model.enums.CertificateType;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;

class CertificatePdfGeneratorTest {

    private final CertificatePdfGenerator generator = new CertificatePdfGenerator();

    private CertificateSnapshot sampleSnapshot(CertificateType type, String gender, String letterheadMode) {
        return new CertificateSnapshot(
            "SKS COLLEGE OF NURSING", "SKSCON", "V. S. Educational Trust", "579/1997",
            "Approved by Govt. Of Tamil Nadu G.O.(MS). No.584",
            "The Tamil Nadu Dr. M.G.R. Medical University, Chennai.",
            "Recognized by The Indian Nursing Council, New Delhi, &\nThe Tamil Nadu Nurses & Midwives Council, Chennai.",
            "No.31, Neikkarapatti, Panamarathupatti Panchayat Union, Salem – 636010.",
            "97504-56555, 99655-24366", "nursing@sksh.ac.in", "www.sksnursing.org",
            letterheadMode, 45,
            type.name(),
            "SKSCON/B.Sc.(N)/" + type.getCodeSegment() + "-2026/660021607002",
            1,
            "ABARNA E", "ELAMURUGAN K", "AMUTHA E", gender,
            LocalDate.of(2004, 6, 4), "FOUR JUNE TWO THOUSAND FOUR",
            "INDIAN", "HINDU", "BC", "2021660002", "959662021002", "660021607002",
            "Bachelor of Science in Nursing", "B.Sc. Nursing", "B.Sc.(N)",
            4, "FOUR YEARS", "four years",
            LocalDate.of(2022, 3, 21), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31),
            "REFER THE MARK STATEMENT", "COURSE COMPLETED", "GOOD"
        );
    }

    @Test
    void generatesSinglePageValidPdfForTransferCertificateAndPrePrintedMode() throws Exception {
        byte[] fullPdf = generator.generatePdf(
            sampleSnapshot(CertificateType.TRANSFER_CERTIFICATE, "FEMALE", "FULL_LETTERHEAD"),
            "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=" // SVG falls back gracefully to bundled PNG logo
        );
        byte[] prePrintedPdf = generator.generatePdf(
            sampleSnapshot(CertificateType.TRANSFER_CERTIFICATE, "MALE", "PRE_PRINTED_STATIONERY"),
            null
        );

        assertTrue(fullPdf.length > 40000, "Full letterhead TC PDF should include bundled fallback PNG logo");
        assertTrue(prePrintedPdf.length > 500);

        PdfReader r1 = new PdfReader(fullPdf);
        assertEquals(1, r1.getNumberOfPages(), "Transfer Certificate must fit on exactly 1 A4 page");
        String text = new PdfTextExtractor(r1).getTextFromPage(1);
        assertTrue(text.contains("SKS COLLEGE OF NURSING"));
        assertTrue(text.contains("TRANSFER CERTIFICATE"));
        assertTrue(text.contains("SKSCON/B.Sc.(N)/TC-2026/660021607002"));
        assertFalse(text.contains("T.C. No:"), "TC PDF must not print the 'T.C. No:' label prefix");
        assertFalse(text.contains("T.C.No:"), "TC PDF must not print the 'T.C.No:' label prefix");
        assertTrue(text.contains("Register No: 660021607002"));
        assertTrue(text.contains("Roll No: 959662021002"), "TC PDF must print Student Roll No after 'Roll No:'");
        assertFalse(text.contains("Admn.No:"), "TC PDF must not print legacy 'Admn.No:' label");
        assertFalse(text.contains("2021660002"), "TC PDF must not print admissionNumber in place of rollNumber");
        assertTrue(text.contains("01. Name of the Student"));
        assertTrue(text.contains("ABARNA E"));
        assertTrue(text.contains("05. Date of Birth (In Figure)"));
        assertTrue(text.contains("(In words)"));
        assertTrue(text.contains("FOUR JUNE TWO THOUSAND FOUR"));
        assertTrue(text.contains("06. Nationality / Religion / Community"));
        assertTrue(text.contains("13. Conduct and Character"));
        assertTrue(text.contains("College Seal:"));
        assertTrue(text.contains("Principal"));
        r1.close();

        PdfReader r2 = new PdfReader(prePrintedPdf);
        assertEquals(1, r2.getNumberOfPages(), "Pre-printed TC must fit on exactly 1 A4 page");
        String preText = new PdfTextExtractor(r2).getTextFromPage(1);
        assertTrue(preText.contains("SKSCON/B.Sc.(N)/TC-2026/660021607002"));
        assertFalse(preText.contains("T.C. No:"));
        assertTrue(preText.contains("Roll No: 959662021002"));
        assertFalse(preText.contains("Admn.No:"));
        assertFalse(preText.contains("2021660002"));
        r2.close();
    }

    @Test
    void generatesValidCccForAllGendersAndMergesPrintPack() throws Exception {
        byte[] fPdf = generator.generatePdf(sampleSnapshot(CertificateType.COURSE_COMPLETION_CERTIFICATE, "FEMALE", "FULL_LETTERHEAD"), null);
        byte[] mPdf = generator.generatePdf(sampleSnapshot(CertificateType.COURSE_COMPLETION_CERTIFICATE, "MALE", "FULL_LETTERHEAD"), null);
        byte[] oPdf = generator.generatePdf(sampleSnapshot(CertificateType.COURSE_COMPLETION_CERTIFICATE, "OTHER", "FULL_LETTERHEAD"), null);
        byte[] prePrintedPdf = generator.generatePdf(sampleSnapshot(CertificateType.COURSE_COMPLETION_CERTIFICATE, "FEMALE", "PRE_PRINTED_STATIONERY"), null);

        assertTrue(fPdf.length > 40000, "Full letterhead CCC PDF should include bundled fallback PNG logo");

        PdfReader rf = new PdfReader(fPdf);
        assertEquals(1, rf.getNumberOfPages(), "Course Completion Certificate must fit on exactly 1 A4 page");
        String fText = new PdfTextExtractor(rf).getTextFromPage(1).replaceAll("\\s+", " ");
        assertTrue(fText.contains("SKS COLLEGE OF NURSING"));
        assertTrue(fText.contains("COURSE COMPLETION CERTIFICATE"));
        assertTrue(fText.contains("Register No: 660021607002"));
        assertTrue(fText.contains("Ms. ABARNA E"));
        assertTrue(fText.contains("21.03.2022 to 31.03.2026"));
        assertTrue(fText.contains("She has successfully completed the course"));
        assertTrue(fText.contains("During this period her conduct and character were found to be good."));
        assertTrue(fText.contains("Date: 31/03/2026"));
        assertTrue(fText.contains("College Seal:"));
        assertTrue(fText.contains("Principal"));
        rf.close();

        PdfReader rm = new PdfReader(mPdf);
        assertEquals(1, rm.getNumberOfPages());
        String mText = new PdfTextExtractor(rm).getTextFromPage(1).replaceAll("\\s+", " ");
        assertTrue(mText.contains("Mr. ABARNA E"));
        assertTrue(mText.contains("He has successfully completed the course"));
        assertTrue(mText.contains("During this period his conduct and character were found to be good."));
        rm.close();

        PdfReader ro = new PdfReader(oPdf);
        assertEquals(1, ro.getNumberOfPages());
        String oText = new PdfTextExtractor(ro).getTextFromPage(1).replaceAll("\\s+", " ");
        assertTrue(oText.contains("They have successfully completed the course"));
        assertTrue(oText.contains("During this period their conduct and character were found to be good."));
        ro.close();

        PdfReader rp = new PdfReader(prePrintedPdf);
        assertEquals(1, rp.getNumberOfPages(), "Pre-printed CCC must fit on exactly 1 A4 page");
        rp.close();

        byte[] merged = generator.mergePdfs(List.of(fPdf, mPdf, oPdf));
        PdfReader reader = new PdfReader(merged);
        assertEquals(3, reader.getNumberOfPages());
        reader.close();
    }
}
