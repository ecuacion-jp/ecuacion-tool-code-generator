/*
 * Copyright © 2012 ecuacion.jp (info@ecuacion.jp)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package jp.ecuacion.tool.codegenerator.core.generator.entity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.junit.jupiter.api.io.TempDir;

/** Provides utilities to generate the source from the actual Excel template. */
abstract class AbstractGenerationTest {

  protected static final Path TEMPLATE =
      Path.of("../excel-format/db-column-definitions_fmt-v5.0.0-ja_my-app.xlsx");
  protected static final String HEADER_TABLE = "テーブル名";
  protected static final String HEADER_COLUMN = "カラム名";
  protected static final String HEADER_DATA_TYPE = "dataType";
  protected static final String HEADER_SURROGATE_KEY = "Surrogate key ";
  protected static final String HEADER_AUTO_NUMBER = "自動採番";
  protected static final String HEADER_DISPLAY_NAME = "カラム表示名（デフォルト言語）";
  protected static final String DT_ID = "DT_SERIAL";
  protected static final String MARK = "○";

  @TempDir
  @SuppressWarnings("null")
  Path dir;

  protected void fillRows(Sheet sheet, List<Map<String, String>> rows) {
    int rowIndex = 5;
    for (Map<String, String> row : rows) {
      for (Map.Entry<String, String> entry : row.entrySet()) {
        set(sheet, rowIndex, header(sheet, entry.getKey()), entry.getValue());
      }
      rowIndex++;
    }
  }

  /** Replaces the dynamic array formula, as POI doesn't recalculate it. */
  protected void fillTableList(Sheet sheet, List<String> tables) {
    for (int i = 5; i <= sheet.getLastRowNum(); i++) {
      Row row = sheet.getRow(i);
      Cell cell = row == null ? null : row.getCell(0);
      if (cell != null) {
        if (cell.isPartOfArrayFormulaGroup()) {
          sheet.removeArrayFormula(cell);
        }
        cell.setBlank();
      }
    }
    for (int i = 0; i < tables.size(); i++) {
      set(sheet, 5 + i, 0, tables.get(i));
      set(sheet, 5 + i, header(sheet, "テーブル表示名（デフォルト言語）"), tables.get(i));
    }
  }

  protected int header(Sheet sheet, String label) {
    for (Cell cell : sheet.getRow(4)) {
      if (cell.getCellType() == CellType.STRING && cell.getStringCellValue().equals(label)) {
        return cell.getColumnIndex();
      }
    }
    throw new IllegalArgumentException("Header not found: " + label);
  }

  protected void setting(Sheet sheet, String category, String item, String value) {
    for (Row row : sheet) {
      if (category.equals(string(row.getCell(1))) && item.equals(string(row.getCell(3)))) {
        set(sheet, row.getRowNum(), 6, value);
        return;
      }
    }
    throw new IllegalArgumentException("Setting not found: " + category + "." + item);
  }

  protected String string(Cell cell) {
    return cell != null && cell.getCellType() == CellType.STRING ? cell.getStringCellValue() : "";
  }

  protected void set(Sheet sheet, int rowIndex, int columnIndex, String value) {
    Row row = sheet.getRow(rowIndex) == null ? sheet.createRow(rowIndex) : sheet.getRow(rowIndex);
    row.getCell(columnIndex, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK).setCellValue(value);
  }

  protected String entity(String name) throws IOException {
    return generated("entity/" + name + ".java");
  }

  protected String generated(String relativePath) throws IOException {
    return Files.readString(
        dir.resolve("out/app/src/main/java/jp/example/app/base/" + relativePath),
        StandardCharsets.UTF_8);
  }
}
