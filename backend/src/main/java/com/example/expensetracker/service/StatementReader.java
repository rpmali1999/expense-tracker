package com.example.expensetracker.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Reads Excel and PDF files into plain rows/lines. Everything after this is shared with CSV import. */
final class StatementReader {

    private StatementReader() {}

    /** Rows of the first sheet that has a header row with date and amount columns (or the first non-empty sheet). */
    static List<List<String>> excelToRows(byte[] bytes) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            List<List<String>> firstNonEmpty = null;
            for (Sheet sheet : workbook) {
                List<List<String>> rows = new ArrayList<>();
                for (Row row : sheet) {
                    int last = Math.max(row.getLastCellNum(), 0);
                    List<String> cells = new ArrayList<>(last);
                    boolean any = false;
                    for (int c = 0; c < last; c++) {
                        String text = cellText(row.getCell(c));
                        if (!text.isBlank()) any = true;
                        cells.add(text);
                    }
                    if (any) rows.add(cells);
                }
                if (ImportService.findHeaderRow(rows) >= 0) return rows;
                if (firstNonEmpty == null && !rows.isEmpty()) firstNonEmpty = rows;
            }
            return firstNonEmpty != null ? firstNonEmpty : new ArrayList<>();
        } catch (EncryptedDocumentException e) {
            throw new IllegalArgumentException(
                    "This Excel file is password protected. Remove the password in Excel and try again.");
        }
    }

    private static String cellText(Cell cell) {
        if (cell == null) return "";
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) type = cell.getCachedFormulaResultType();
        switch (type) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                // Real Excel dates become yyyy-MM-dd, so they don't depend on how the cell is formatted.
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                return BigDecimal.valueOf(cell.getNumericCellValue()).toPlainString();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return "";
        }
    }

    /** The text of the PDF, one entry per line, in reading order. */
    static List<String> pdfLines(byte[] bytes, String password) throws IOException {
        boolean hasPassword = password != null && !password.isEmpty();
        try (PDDocument document = hasPassword ? Loader.loadPDF(bytes, password) : Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return Arrays.asList(stripper.getText(document).split("\\r?\\n"));
        } catch (InvalidPasswordException e) {
            throw new IllegalArgumentException(hasPassword
                    ? "The PDF password is not correct."
                    : "This PDF is password protected. Type its password in the box next to the file and try again.");
        }
    }
}
