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
package jp.ecuacion.tool.codegenerator.core.generator.record;

import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.BIG_DECIMAL;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.BIG_INTEGER;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.BOOLEAN;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.DATE;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.DATE_TIME;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.DOUBLE;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.ENUM;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.FLOAT;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.INTEGER;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.LONG;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.SHORT;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.STRING;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.TIME;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.TIMESTAMP;
import static jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum.YEAR_MONTH;

import java.lang.annotation.ElementType;
import java.util.Arrays;
import java.util.List;
import jp.ecuacion.lib.core.constant.EclibCoreConstants;
import jp.ecuacion.lib.core.util.StringUtil;
import jp.ecuacion.tool.codegenerator.core.constant.Constants;
import jp.ecuacion.tool.codegenerator.core.dto.DataTypeInfo;
import jp.ecuacion.tool.codegenerator.core.dto.DbOrClassColumnInfo;
import jp.ecuacion.tool.codegenerator.core.dto.DbOrClassColumnInfo.RelationRefInfo;
import jp.ecuacion.tool.codegenerator.core.dto.DbOrClassTableInfo;
import jp.ecuacion.tool.codegenerator.core.enums.DataKindEnum;
import jp.ecuacion.tool.codegenerator.core.enums.DataTypeKataEnum;
import jp.ecuacion.tool.codegenerator.core.enums.RelationKindEnum;
import jp.ecuacion.tool.codegenerator.core.generator.AbstractTableGen;
import jp.ecuacion.tool.codegenerator.core.generatorhelper.util.AnnotationGenUtil;
import jp.ecuacion.tool.codegenerator.core.generatorhelper.util.ColumnGenUtil;
import jp.ecuacion.tool.codegenerator.core.generatorhelper.util.ColumnGenUtil.ColFormat;
import org.apache.commons.lang3.StringUtils;

/**
 * Abstract base class for record (DTO) source code generators, providing shared header, field,
 * constructor, and accessor generation logic.
 */
public abstract class AbstractBaseRecordGen extends AbstractTableGen {

  protected ColumnGenUtil code = new ColumnGenUtil();

  /** Generates the class header (package, imports, class declaration) for the given table. */
  protected abstract void generateHeader(DbOrClassTableInfo ti);

  /** Generates additional methods specific to the concrete record generator type. */
  protected abstract void generateMethods(DbOrClassTableInfo ti);

  /**
   * Hook called at the end of the entity-arg constructor's own/relation field assignments, letting
   * subclasses append initialization code (e.g. building the ids/optimisticLockVersions snapshot).
   * Default is no-op.
   */
  protected void generateIdsAndVersionsInit(DbOrClassTableInfo ti) {}

  /** Constructs an instance for the specified data kind. */
  public AbstractBaseRecordGen(DataKindEnum xmlFilePostFix) {
    super(xmlFilePostFix);
  }

  /**
   * Iterates over the table list, generates each record source file, and writes it to the output
   * directory.
   */
  protected void internalGenerate(List<DbOrClassTableInfo> tiList, boolean isAppCommon) {
    for (DbOrClassTableInfo ti : tiList) {
      sb = new StringBuilder();

      generateHeader(ti);
      generateFieldsCommon(ti);
      generateFieldNameCommon(ti, isAppCommon ? "AppCommon" : ti.getNameCpCamel());
      generateStaticInitializerCommon(ti);
      generateConstNoArgsCommon(ti);
      generateConstEntityArgCommon(ti, isAppCommon);
      createConstRecArgCommon(ti, isAppCommon);
      createAccessorCommon(ti);
      createListsForHtmlSelectCommon(ti);
      generateMethods(ti);

      sb.append("}" + RT);

      outputFile(sb, getFilePath("record"), ti.getNameCpCamel() + "BaseRecord.java");
    }
  }

  /**
   * Generates the package declaration, imports, and common class-level annotations for the record
   * class.
   */
  protected void generateHeaderCommon(DbOrClassTableInfo ti, String... imps) {
    sb.append("package " + rootBasePackage + ".base.record;" + RT2);

    ImportBlock imp = new ImportBlock();
    imp.add(imps);

    // Add kata-dependent imports.
    if (ti != null && ti.columnList != null) {
      ti.columnList.stream()
          .peek(ci -> imp.add(code.getHelper(ci.getDtInfo().getKata()).getNeededImports(ci)))
          // Add validators.
          .filter(ci -> !ci.getIsJavaOnly())
          .forEach(ci -> imp.add(AnnotationGenUtil.getNeededImports(ci.getValidatorList(false))));

      // Add DateTimeFormatter when the kata is timestamp.
      if (ti.hasColumnWithAnyOfKatas(TIMESTAMP, DATE_TIME, DATE, TIME, YEAR_MONTH)) {
        imp.add("java.time.format.DateTimeFormatter");
      }

      if (ti.hasColumnWithKata(ENUM)) {
        imp.add("java.util.List", "java.util.Locale", EclibCoreConstants.PKG + ".util.EnumUtil");
        ti.getColumnListWithKata(ENUM).stream()
            .forEach(ci -> imp.add(rootBasePackage + ".base.enums." + code.getJavaKata(ci)));
      }

      if (ti.hasColumnWithKata(BOOLEAN)) {
        imp.add("java.util.List", "java.util.Locale",
            EclibCoreConstants.PKG + ".util.PropertiesFileUtil");
      }

      // Add @Valid imports for relation columns
      if ((ti.hasRelationColumn() || ti.hasBidirectionalRelationRefColumn())
          && getInfo().getSysCmnRootInfo().isFrameworkKindSpring()) {
        imp.add("jakarta.validation.Valid");
      }

      // Add @ItemNameKeyClass import when it's specified to relation fields
      if (ti.columnList.stream().anyMatch(DbOrClassColumnInfo::hasRelationItemNameKeyClass)) {
        imp.add(ITEM_NAME_KEY_CLASS_IMPORT);
      }

      // Add imports for columns referred by bidirectional relation.
      ti.columnList.stream().filter(ci -> ci.hasBidirectionalRelationRef())
          .map(ci -> ci.getBidirectionalRelationRefInfoList()).flatMap(l -> l.stream())
          .filter(info -> info.getRelationKind() == RelationKindEnum.ONE_TO_MANY)
          .forEach(info -> imp.add("java.util.ArrayList", "java.util.List", rootBasePackage
              + ".base.entity." + StringUtil.getUpperCamelFromSnake(info.getOrgTableName())));
    }

    // output
    sb.append(imp.outputStr() + RT);
  }

  /** Appends field declarations for all columns of the table to the output buffer. */
  protected void generateFieldsCommon(DbOrClassTableInfo ti) {
    ti.columnList.stream().forEach(ci -> fieldDefinition(ci));
    sb.append(RT);
  }

  /**
   * Appends a nested {@code Fields} class extending the corresponding entity's {@code Fields},
   * adding a String constant per java-only column (a column that exists only on the record, not
   * on the entity, e.g. {@code createUserName}). Columns shared with the entity are not
   * redeclared here: they are already available through the extended entity {@code Fields}.
   *
   * @param entityClassName simple name of the entity class this record is generated from (e.g.
   *     {@code "AppCommon"} or {@code "DriveRecord"}); already imported by {@code
   *     generateHeaderCommon}.
   */
  protected void generateFieldNameCommon(DbOrClassTableInfo ti, String entityClassName) {
    sb.append(
        T1 + "public static final class Fields extends " + entityClassName + ".Fields {" + RT);
    for (DbOrClassColumnInfo ci : ti.columnList.stream().filter(e -> e.getIsJavaOnly()).toList()) {
      sb.append(T2 + "public static final String " + ci.getName() + " = \""
          + StringUtil.getLowerCamelFromSnake(ci.getName()) + "\";" + RT);
    }
    sb.append(T1 + "}" + RT2);
  }

  /**
   * Returns the Java type of the record field for the given kata.
   *
   * <p>Values are mostly held as strings for screens, but {@code BOOLEAN} (e.g. for radio
   *     buttons) and {@code BINARY} (no meaningful string form) are held as they are.</p>
   */
  private String getRecordKata(DataTypeKataEnum kata) {
    return switch (kata) {
      case BOOLEAN -> "Boolean";
      case BINARY -> "byte[]";
      default -> "String";
    };
  }

  private void fieldDefinition(DbOrClassColumnInfo ci) {
    final String refEnName =
        ci.getRelationRefTable() == null ? null : ci.getRelationRefTableCamel();
    String kata = getRecordKata(ci.getDtInfo().getKata());

    sb.append(AnnotationGenUtil.getCode(ci.getValidatorList(false), ElementType.FIELD));

    if (ci.isRelation()) {
      sb.append(T1 + "@Valid" + RT);
      appendItemNameKeyClass(ci.getRelationItemNameKeyClass());
    }

    String rel =
        StringUtils.capitalize(refEnName) + "BaseRecord " + ci.getRelationFieldName();
    sb.append(
        T1 + "protected " + (ci.isRelation() ? rel : kata + " " + ci.getNameCamel()) + ";" + RT);

    // Add method for bidirectional relation if the column has it.
    for (RelationRefInfo info : ci.getBidirectionalRelationRefInfoList()) {
      sb.append(T1 + "@Valid" + RT);
      appendItemNameKeyClass(info.getDstItemNameKeyClassToReferOrgTable());
      boolean is1To1 = info.getRelationKind() == RelationKindEnum.ONE_TO_ONE;
      String recKata = is1To1 ? info.getOrgTableNameCpCamel() + "BaseRecord"
          : "List<" + info.getOrgTableNameCpCamel() + "BaseRecord>";
      String postfix = (is1To1 ? "" : " = new ArrayList<>()") + ";" + RT;

      sb.append(T1 + "protected " + recKata + " "
          + info.getEmptyConsideredFieldNameToReferFromTable() + postfix);
    }
  }

  /**
   * Appends a static initializer that populates the string length map for all applicable column
   * types.
   *
   * <p>The lengths are registered with the BaseRecord class itself as the key
   *     ({@code getStringLengthMap(XxxBaseRecord.class)}) so that fields with the same name
   *     in different tables don't overwrite each other.</p>
   */
  protected void generateStaticInitializerCommon(DbOrClassTableInfo ti) {
    sb.append(T1 + "static {" + RT);

    List<DataTypeKataEnum> kataList = Arrays.asList(new DataTypeKataEnum[] {STRING, SHORT, INTEGER,
        LONG, FLOAT, DOUBLE, BIG_INTEGER, BIG_DECIMAL, TIMESTAMP, DATE_TIME});

    String baseRecordClass = ti.getNameCpCamel() + "BaseRecord.class";
    ti.columnList.stream().filter(ci -> kataList.contains(ci.getDtInfo().getKata()))
        .forEach(ci -> sb.append(T2 + "getStringLengthMap(" + baseRecordClass + ").put(\""
            + ci.getNameCamel() + "\", " + ci.getDtInfo().getMaxLength() + ");" + RT));

    sb.append(T1 + "}" + RT2);
  }

  /** Appends the no-args constructor and, if the table has relations, a count-arg constructor. */
  protected void generateConstNoArgsCommon(DbOrClassTableInfo ti) {
    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord() {" + RT);

    boolean bl = ti.hasAnyRelationsOrRefs();
    sb.append(
        T2 + (bl ? "this(" + Constants.OBJECT_CONSTRUCTION_COUNT + ")" : "super()") + ";" + RT);

    sb.append(T1 + "}" + RT2);

    // Next method not needed for tableInfo without relation or reference.
    if (!ti.hasAnyRelationsOrRefs()) {
      return;
    }

    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord(int count) {" + RT);
    sb.append(T2 + "super();" + RT2);
    sb.append(T2 + "count--;" + RT2);

    insideCreateConstNoArgs(ti);
    sb.append(T1 + "}" + RT2);
  }

  /**
   * Appends the body of the no-args constructor, initializing relation fields with a depth-limited
   * count.
   */
  protected void insideCreateConstNoArgs(DbOrClassTableInfo ti) {
    sb.append(T2 + "if (count > 0) {" + RT);

    for (DbOrClassColumnInfo ci : ti.columnList) {
      if (ci.isRelation()) {
        sb.append(T3 + ci.getRelationFieldName() + " = new "
            + StringUtils.capitalize(ci.getRelationRefTableCamel()) + "BaseRecord("
            + (getInfo().getTableInfo(ci.getRelationRefTable()).hasAnyRelationsOrRefs() ? "count"
                : "")
            + ") {public Item[] customizedItems() {return null;}};" + RT);
      }

      // Add field for bidirectional relation.
      if (ci.hasBidirectionalRelationRef()) {
        for (RelationRefInfo info : ci.getBidirectionalRelationRefInfoList()) {
          if (info.getRelationKind() == RelationKindEnum.ONE_TO_ONE) {
            sb.append(T3 + info.getEmptyConsideredFieldNameToReferFromTable() + " = new "
                + info.getOrgTableNameCpCamel()
                + "BaseRecord(count) {public Item[] customizedItems() {return null;}};" + RT);
          }
        }
      }
    }

    sb.append(T2 + "}" + RT);
  }

  /**
   * Generates the entity-argument constructor that copies entity field values into the record, with
   * relation support.
   */
  public void generateConstEntityArgCommon(DbOrClassTableInfo ti, boolean isAppCommon) {
    boolean bl = ti.hasAnyRelationsOrRefs();

    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord(" + ti.getNameCpCamel()
        + " e, DatetimeFormatParameters params) {" + RT);
    sb.append(T2 + (bl ? "this(e, params, " + Constants.OBJECT_CONSTRUCTION_COUNT + ")"
        : "super(" + (isAppCommon ? "" : "e, ") + "params)") + ";" + RT);

    if (!bl) {
      insideConstEntityArg(ti, false);
      generateIdsAndVersionsInit(ti);
    }

    sb.append(T1 + "}" + RT2);

    // Next method not needed for tableInfo without relation or reference.
    if (!ti.hasAnyRelationsOrRefs()) {
      return;
    }

    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord(" + ti.getNameCpCamel()
        + " e, DatetimeFormatParameters params, int count) {" + RT);
    sb.append(T2 + "super(e, params);" + RT2);
    sb.append(T2 + "count--;" + RT2);

    insideConstEntityArg(ti, true);
    generateIdsAndVersionsInit(ti);

    // Add field for bidirectional relation.
    if (ti.hasBidirectionalRelationRefColumn()) {
      sb.append(RT);
      sb.append(T2 + "if (count > 0) {" + RT);

      for (DbOrClassColumnInfo ci : ti.columnList) {
        if (ci.hasBidirectionalRelationRef()) {
          for (RelationRefInfo bi : ci.getBidirectionalRelationRefInfoList()) {
            String refEnNameCp = bi.getOrgTableNameCpCamel();
            String refFiName = bi.getEmptyConsideredFieldNameToReferFromTable();
            String refFiNameCp = StringUtils.capitalize(refFiName);
            boolean hasRelOrRef =
                getInfo().getTableInfo(bi.getOrgTableName()).hasAnyRelationsOrRefs();
            String newRecPostfix = ", params" + (hasRelOrRef ? ", count" : "")
                + ") {public Item[] customizedItems() {return null;}}";

            if (bi.getRelationKind() == RelationKindEnum.ONE_TO_ONE) {
              sb.append(T3 + refFiName + " = (e.get" + refFiNameCp + "() == null) ? null : new "
                  + refEnNameCp + "BaseRecord(e.get" + refFiNameCp + "()" + newRecPostfix + ";"
                  + RT);

            } else {
              sb.append(T3 + "if (e.get" + refFiNameCp + "() != null) {" + RT);
              sb.append(T4 + "for (" + refEnNameCp + " en : e.get" + refFiNameCp + "()) {" + RT);
              sb.append(T5 + refFiName + ".add(new " + refEnNameCp + "BaseRecord(en" + newRecPostfix
                  + ");" + RT);
              sb.append(T4 + "}" + RT);
              sb.append(T3 + "}" + RT);
            }
          }
        }
      }

      sb.append(T2 + "}" + RT);
    }

    sb.append(T1 + "}" + RT2);
  }

  /**
   * Appends field assignment statements that map entity values to record fields, handling relations
   * and data-type conversions.
   */
  protected void insideConstEntityArg(DbOrClassTableInfo tableInfo, boolean isCalledFromB2) {
    for (DbOrClassColumnInfo ci : tableInfo.columnList.stream().filter(e -> !e.getIsJavaOnly())
        .toList()) {
      String fiNameCp = StringUtil.getUpperCamelFromSnake(ci.getName());
      String fiName = StringUtil.getLowerCamelFromSnake(ci.getName());
      DataTypeInfo dtInfo = ci.getDtInfo();

      if (ci.isRelation()) {
        sb.append(
            isCalledFromB2
                ? T2 + "if (count > 0 && e.get" + ci.getRelationFieldNameCp()
                    + "() != null) {" + RT
                : "");

        boolean hasRel = getInfo().getTableInfo(ci.getRelationRefTable()).hasAnyRelationsOrRefs();
        sb.append((isCalledFromB2 ? T3 : T2) + "this." + ci.getRelationFieldName()
            + " = new " + ci.getRelationRefTableCpCamel() + "BaseRecord(e.get"
            + ci.getRelationFieldNameCp() + "(), params" + (hasRel ? ", count" : "")
            + ") {public Item[] customizedItems() {return null;}};" + RT);

        sb.append(isCalledFromB2 ? T2 + "}" + RT : "");

      } else {
        String kata = StringUtil.getUpperCamelFromSnake(dtInfo.getKata().toString());
        String forTimeZone = dtInfo.getKata() == TIMESTAMP || dtInfo.getKata() == DATE_TIME
            ? ".withOffsetSameInstant(params.getZoneOffset())"
            : "";
        String get = "e.get" + fiNameCp + "()";

        switch (dtInfo.getKata()) {
          case STRING, BOOLEAN, BINARY -> sb
              .append(T2 + "this." + fiName + " = " + get + ";" + RT);
          case INTEGER, SHORT, LONG, FLOAT, DOUBLE, ENUM -> sb.append(T2 + "this." + fiName + " = ("
              + get + " == null) ? \"\" : "
              + (dtInfo.getKata() == ENUM ? get + ".getCode();" : kata + ".toString(" + get + ");")
              + RT);
          case DATE, TIME, DATE_TIME, TIMESTAMP, YEAR_MONTH -> sb.append(T2 + "this." + fiName
              + " = e.get" + fiNameCp + "() == null ? \"\" : e.get" + fiNameCp + "()" + forTimeZone
              + ".format(DateTimeFormatter.ofPattern(dateTimeFormatParams.get" + kata
              + "Format()));" + RT);
          // toPlainString() is used since toString() can return the exponential notation.
          case BIG_DECIMAL -> sb.append(T2 + "this." + fiName + " = (" + get
              + " == null) ? \"\" : " + get + ".toPlainString();" + RT);
          default -> sb.append(T2 + "this." + fiName + " = " + get + ".toString();" + RT);
        }
      }
    }
  }

  /**
   * Generates a copy constructor that clones all fields from another record instance, with relation
   * support.
   */
  protected void createConstRecArgCommon(DbOrClassTableInfo ti, boolean isAppCommon) {

    boolean bl = ti.hasAnyRelationsOrRefs();

    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord(" + ti.getNameCpCamel()
        + "BaseRecord rec) {" + RT);
    sb.append(T2 + (bl ? "this(rec, " + Constants.OBJECT_CONSTRUCTION_COUNT + ")"
        : "super(rec" + (isAppCommon ? ".getDateTimeFormatParams()" : "") + ")") + ";" + RT);

    if (!bl) {
      insideConstRecArg(ti);
    }

    sb.append(T1 + "}" + RT2);

    // Next method not needed for tableInfo without relation or reference.
    if (!ti.hasAnyRelationsOrRefs()) {
      return;
    }

    sb.append(T1 + "public " + ti.getNameCpCamel() + "BaseRecord(" + ti.getNameCpCamel()
        + "BaseRecord rec, int count) {" + RT);
    sb.append(T2 + "super(rec);" + RT2);
    sb.append(T2 + "count--;" + RT2);

    insideConstRecArg(ti);

    sb.append(T1 + "}" + RT2);
  }

  private void insideConstRecArg(DbOrClassTableInfo tableInfo) {
    if (!tableInfo.hasAnyRelationsOrRefs()) {
      return;
    }

    for (DbOrClassColumnInfo ci : tableInfo.columnList) {
      String lefthand = "rec.get" + ci.getNameCpCamel();

      if (ci.isRelation()) {
        sb.append(T2 + "this." + ci.getRelationFieldName() + " = new "
            + ci.getRelationRefTableCpCamel() + "BaseRecord("
            + (getInfo().getTableInfo(ci.getRelationRefTable()).hasAnyRelationsOrRefs() ? "count"
                : "")
            + ") {public Item[] customizedItems() {return null;}};" + RT);
      }

      sb.append(
          T2 + "this." + (ci.isRelation() ? "set" + ci.getNameCpCamel() + "(" + lefthand + "())"
              : ci.getNameCamel() + " = " + lefthand + "()") + ";" + RT);
    }
  }

  /** Generates getters and setters for all columns of the table, including relation fields. */
  protected void createAccessorCommon(DbOrClassTableInfo tableInfo) {
    for (DbOrClassColumnInfo ci : tableInfo.columnList) {
      String fiName = ci.getNameCamel();
      String fiNameCp = ci.getNameCpCamel();
      String relFiName = ci.getRelationFieldName();
      String relRefColNameCp =
          ci.getRelationRefCol() == null ? null : ci.getRelationRefColCpCamel();

      sb.append(T1 + "// accessor:" + fiName + RT);

      DataTypeInfo dtInfo = ci.getDtInfo();
      String recKata = getRecordKata(dtInfo.getKata());
      final String javaKata = code.getJavaKata(ci);

      // When the object field name equals the column name, the String-based accessor would
      // produce a duplicate method name with the Record-based accessor generated below.
      // In that case, skip the String accessor: the Record accessor alone is sufficient.
      boolean skipStringAccessor = ci.isRelation() && relFiName.equals(fiName);

      if (!skipStringAccessor) {
        // getter
        sb.append(T1 + "public " + recKata + " get" + fiNameCp + "() {" + RT);
        String getRel =
            relFiName + " == null ? null : " + relFiName + ".get" + relRefColNameCp + "()";
        sb.append(T2 + "return " + (ci.isRelation() ? getRel : fiName) + ";" + RT);
        sb.append(T1 + "}" + RT2);

        // setter
        String setRel = relFiName + ".set" + relRefColNameCp + "(" + fiName + ")";
        sb.append(T1 + "public void set" + fiNameCp + "(" + recKata + " " + fiName + ") {" + RT);
        sb.append(T2 + "this." + (ci.isRelation() ? setRel : fiName + " = " + fiName) + ";" + RT);
        sb.append(T1 + "}" + RT2);
      }

      // getter with OfEntityDataType
      if (ColumnGenUtil.ofEntityTypeMethodAvailableDataTypeList.contains(dtInfo.getKata())) {
        sb.append(T1 + "public " + javaKata + " get" + fiNameCp + "OfEntityDataType() {" + RT);
        sb.append(T2 + "return (get" + fiNameCp + "() == null || get" + fiNameCp
            + "().equals(\"\")) ? null : ");

        if (ci.isRelation()) {
          sb.append(code.generateString(ci, ColFormat.GET_OF_ENTITY_DATA_TYPE) + ";" + RT);

        } else {
          switch (dtInfo.getKata()) {
            case DATE, TIME, DATE_TIME, TIMESTAMP, YEAR_MONTH -> sb.append(javaKata + ".parse("
                + fiName + ", DateTimeFormatter.ofPattern(dateTimeFormatParams.get"
                + code.capitalCamel(dtInfo.getKata().toString()) + "Format()));" + RT);
            case ENUM -> sb
                .append("EnumUtil.getEnumFromCode(" + javaKata + ".class, " + fiName + ");" + RT);
            // BigDecimal has no valueOf(String).
            case BIG_DECIMAL -> sb.append(
                "new " + javaKata + "(" + fiName + ".replaceAll(\",\", \"\"));" + RT);
            default -> sb
                .append(javaKata + ".valueOf(" + fiName + ".replaceAll(\",\", \"\"));" + RT);
          }
        }

        sb.append(T1 + "}" + RT2);
      }

      // accessor for relation field
      if (ci.isRelation()) {
        String relEntity = ci.getRelationRefTable() == null ? null : ci.getRelationRefTableCamel();
        createAccessorForRelation(relEntity, relFiName, null);
      }

      // accessor for bidirectional relation
      ci.getBidirectionalRelationRefInfoList().stream()
          .forEach(info -> createAccessorForRelation(info.getOrgTableNameCamel(),
              info.getEmptyConsideredFieldNameToReferFromTable(), info));
    }
  }

  private void createAccessorForRelation(@org.jspecify.annotations.Nullable String relEntityNameLw,
      @org.jspecify.annotations.Nullable String relFieldName,
      @org.jspecify.annotations.Nullable RelationRefInfo info) {
    String relDataType = StringUtils.capitalize(relEntityNameLw) + "BaseRecord";
    if (info != null && info.getRelationKind() == RelationKindEnum.ONE_TO_MANY) {
      relFieldName = info.getEmptyConsideredFieldNameToReferFromTable();
      relDataType = "List<" + relDataType + ">";
    }

    sb.append(
        T1 + "public " + relDataType + " get" + StringUtils.capitalize(relFieldName) + "() {" + RT);
    sb.append(T2 + "return " + relFieldName + ";" + RT);
    sb.append(T1 + "}" + RT2);

    sb.append(T1 + "public void set" + StringUtils.capitalize(relFieldName) + "(" + relDataType
        + " " + relFieldName + ") {" + RT);
    sb.append(T2 + "this." + relFieldName + " = " + relFieldName + ";" + RT);
    sb.append(T1 + "}" + RT2);
  }

  /**
   * Generates list for UI dropdown lists.
   */
  protected void createListsForHtmlSelectCommon(DbOrClassTableInfo ti) {
    for (DbOrClassColumnInfo ci : ti.getColumnListWithAnyOfKatas(ENUM, BOOLEAN)) {
      DataTypeInfo dtInfo = ci.getDtInfo();

      // Obtain list.
      sb.append(T1 + "public List<String[]> get" + ci.getNameCpCamel()
          + "List(Locale locale, String options) {" + RT);

      switch (dtInfo.getKata()) {
        case ENUM -> sb.append(T2 + "return EnumUtil.getListForHtmlSelect(" + code.getJavaKata(ci)
            + ".class, locale, options);" + RT);
        case BOOLEAN -> sb.append(T2 + "return getBooleanDropdownList(locale, \""
            + ci.getNameCamel() + "\", options);" + RT);
        default -> {
        }
      }

      sb.append(T1 + "}" + RT2);

      // Obtain name.
      sb.append(T1 + "public String get" + ci.getNameCpCamel() + "Name(Locale locale) {" + RT);

      if (dtInfo.getKata() == ENUM) {
        sb.append(T2 + "return EnumUtil.getEnumFromCode(" + code.getJavaKata(ci) + ".class, get"
            + ci.getNameCpCamel() + "()).getDisplayName(locale);" + RT);

      } else if (dtInfo.getKata() == BOOLEAN) {
        sb.append(T2 + "return PropertiesFileUtil.getMessage(locale, \"boolean." + ci.getNameCamel()
            + ".\" + " + ci.getNameCamel() + ");" + RT);
      }

      sb.append(T1 + "}" + RT2);
    }
  }
}
