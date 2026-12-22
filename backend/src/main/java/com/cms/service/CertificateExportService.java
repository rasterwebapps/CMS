package com.cms.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import com.cms.dto.certificate.CertificateResponse;
import com.cms.util.export.ExportMetadata;
import com.cms.util.export.PdfExportUtil;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.pdf.PdfPTable;

@Service
public class CertificateExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(ZoneId.systemDefault());

    public byte[] exportExcel(List<CertificateResponse> rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Certificates Register");
            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            String[] headers = {
                "Certificate No", "Type", "Version", "Status", "Student Name",
                "Register No", "Admission No", "Course", "Cohort",
                "Course Start", "Date of Leaving", "Issue Date", "Conduct",
                "Issued By", "Issued At", "Reprints", "Clearance Override"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (CertificateResponse c : rows) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(safe(c.certificateNumber()));
                row.createCell(1).setCellValue(c.certificateType() != null ? c.certificateType().getDisplayName() : "");
                row.createCell(2).setCellValue("v" + c.version());
                row.createCell(3).setCellValue(c.status() != null ? c.status().name() : "");
                row.createCell(4).setCellValue(safe(c.studentName()));
                row.createCell(5).setCellValue(safe(c.universityRegistrationNumber()));
                row.createCell(6).setCellValue(safe(c.admissionNumber()));
                row.createCell(7).setCellValue(safe(c.courseName()));
                row.createCell(8).setCellValue(safe(c.cohortName()));
                row.createCell(9).setCellValue(c.courseStartDate() != null ? c.courseStartDate().format(DATE_FMT) : "");
                row.createCell(10).setCellValue(c.dateOfLeaving() != null ? c.dateOfLeaving().format(DATE_FMT) : "");
                row.createCell(11).setCellValue(c.issueDate() != null ? c.issueDate().format(DATE_FMT) : "");
                row.createCell(12).setCellValue(safe(c.conductAndCharacter()));
                row.createCell(13).setCellValue(safe(c.issuedBy()));
                row.createCell(14).setCellValue(c.issuedAt() != null ? TS_FMT.format(c.issuedAt()) : "");
                row.createCell(15).setCellValue(c.reprintCount());
                row.createCell(16).setCellValue(c.clearancePassed() ? "Cleared" : "Admin Override");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    public byte[] exportPdf(List<CertificateResponse> rows, ExportMetadata meta) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = PdfExportUtil.openLandscapeDocument(out, 24f, 24f, 24f, 24f);
            PdfExportUtil.writeTitleAndMetadata(doc, meta);

            Font hdrFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, java.awt.Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 7.5f);

            List<String> headers = List.of(
                "Certificate No", "Type", "Ver", "Status", "Student Name",
                "Register No", "Course", "Leaving Date", "Issue Date", "Issued By", "Reprints"
            );
            float[] widths = {17f, 11f, 4f, 8f, 14f, 11f, 10f, 8f, 8f, 5f, 4f};
            PdfPTable table = PdfExportUtil.createHeaderTable(headers, widths, hdrFont);
            table.setHeaderRows(1);

            for (int i = 0; i < rows.size(); i++) {
                CertificateResponse c = rows.get(i);
                java.awt.Color bg = (i % 2 == 1) ? PdfExportUtil.ALT_BG : null;
                PdfExportUtil.addCell(table, safe(c.certificateNumber()), cellFont, bg, Element.ALIGN_LEFT);
                PdfExportUtil.addCell(table, c.certificateType() != null ? c.certificateType().getCodeSegment() : "", cellFont, bg, Element.ALIGN_CENTER);
                PdfExportUtil.addCell(table, "v" + c.version(), cellFont, bg, Element.ALIGN_CENTER);
                PdfExportUtil.addCell(table, c.status() != null ? c.status().name() : "", cellFont, bg, Element.ALIGN_CENTER);
                PdfExportUtil.addCell(table, safe(c.studentName()), cellFont, bg, Element.ALIGN_LEFT);
                PdfExportUtil.addCell(table, safe(c.universityRegistrationNumber()), cellFont, bg, Element.ALIGN_LEFT);
                PdfExportUtil.addCell(table, safe(c.courseName()), cellFont, bg, Element.ALIGN_LEFT);
                PdfExportUtil.addCell(table, c.dateOfLeaving() != null ? c.dateOfLeaving().format(DATE_FMT) : "", cellFont, bg, Element.ALIGN_CENTER);
                PdfExportUtil.addCell(table, c.issueDate() != null ? c.issueDate().format(DATE_FMT) : "", cellFont, bg, Element.ALIGN_CENTER);
                PdfExportUtil.addCell(table, safe(c.issuedBy()), cellFont, bg, Element.ALIGN_LEFT);
                PdfExportUtil.addCell(table, String.valueOf(c.reprintCount()), cellFont, bg, Element.ALIGN_CENTER);
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
