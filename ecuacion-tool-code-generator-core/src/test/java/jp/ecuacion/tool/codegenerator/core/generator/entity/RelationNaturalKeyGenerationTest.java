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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import jp.ecuacion.tool.codegenerator.core.controller.MainController;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests the finders generated for natural keys which contain a relation. */
@DisplayName("Generation of natural keys with relations")
class RelationNaturalKeyGenerationTest extends AbstractGenerationTest {

  private static final String HEADER_NATURAL_KEY = "natural key (unique key)";

  @BeforeEach
  void generate() throws Exception {
    Path excel = dir.resolve("db-column-definitions_fmt-v5.0.0-ja_app.xlsx");
    try (InputStream in = Files.newInputStream(TEMPLATE);
        Workbook wb = WorkbookFactory.create(in);
        OutputStream out = Files.newOutputStream(excel)) {
      fill(wb);
      wb.write(out);
    }

    new MainController().execute(excel.toString(), dir.resolve("out").toString(), false);
  }

  @Test
  @DisplayName("generates one finder when the natural key consists only of a relation")
  void naturalKeyWithOneRelation() throws Exception {
    assertThat(generated("repository/OneKeyBaseRepository.java"))
        .containsOnlyOnce("findByItem_Id(").contains("Optional<OneKey> findByItem_Id(");
  }

  @Test
  @DisplayName("generates both finders when the natural key has another column")
  void naturalKeyWithTwoColumns() throws Exception {
    assertThat(generated("repository/TwoKeyBaseRepository.java"))
        .containsOnlyOnce("findByItem_IdAndNum(")
        .containsOnlyOnce("public List<TwoKey> findByItem_Id(Long id);");
  }

  private void fill(Workbook wb) {
    Sheet settings = wb.getSheet("各種設定");
    setting(settings, "SYSTEM_COMMON", "SYSTEM_NAME", "app");
    setting(settings, "SYSTEM_COMMON", "BASE_PACKAGE", "jp.example.app");
    setting(settings, "SYSTEM_COMMON", "FRAMEWORK_KIND", "Spring Framework");
    setting(settings, "SYSTEM_COMMON", "CHARSET", "UTF-8");
    setting(settings, "SYSTEM_COMMON", "LANG_DEFAULT", "en");
    setting(settings, "OPTIMISTIC_LOCKING", "COLUMN_NAME", "VERSION");
    setting(settings, "OPTIMISTIC_LOCKING", "DATA_TYPE_NAME", DT_ID);

    Sheet dataTypes = wb.getSheet("dataType定義");
    set(dataTypes, 7, 0, DT_ID);
    set(dataTypes, 7, 1, "LONG");

    fillRows(wb.getSheet("DB共通項目定義"), List.of(Map.of(HEADER_COLUMN, "VERSION",
        HEADER_DATA_TYPE, DT_ID, HEADER_DISPLAY_NAME, "version")));

    fillRows(wb.getSheet("DB項目定義"), List.of(
        idColumn("ITEM"),
        idColumn("ONE_KEY"), itemIdColumn("ONE_KEY"),
        idColumn("TWO_KEY"), itemIdColumn("TWO_KEY"),
        Map.of(HEADER_TABLE, "TWO_KEY", HEADER_COLUMN, "NUM", HEADER_DATA_TYPE, DT_ID,
            HEADER_DISPLAY_NAME, "num", HEADER_NATURAL_KEY, MARK)));

    fillTableList(wb.getSheet("テーブル一覧"), List.of("ITEM", "ONE_KEY", "TWO_KEY"));
  }

  private Map<String, String> idColumn(String table) {
    return Map.of(HEADER_TABLE, table, HEADER_COLUMN, "ID", HEADER_DATA_TYPE, DT_ID,
        HEADER_DISPLAY_NAME, "ID", HEADER_SURROGATE_KEY, MARK, HEADER_AUTO_NUMBER, MARK);
  }

  private Map<String, String> itemIdColumn(String table) {
    return Map.of(HEADER_TABLE, table, HEADER_COLUMN, "ITEM_ID", HEADER_DATA_TYPE, DT_ID,
        HEADER_DISPLAY_NAME, "item ID", HEADER_NATURAL_KEY, MARK, "関連：種類", "@ManyToOne",
        "関連：direction", "unidirectional", "関連：参照元変数名", "item", "関連：参照先テーブル", "ITEM",
        "関連：参照先カラム", "ID");
  }
}
