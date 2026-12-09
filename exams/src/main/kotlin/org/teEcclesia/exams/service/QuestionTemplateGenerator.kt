package org.teEcclesia.exams.service

import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.DataValidation
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.util.CellRangeAddressList
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.io.ByteArrayOutputStream

@Component
class QuestionTemplateGenerator {

    fun generate(levelId: Long, levelName: String, topics: List<QuestionTopic>): ByteArray {
        XSSFWorkbook().use { workbook ->
            val headerStyle = createHeaderStyle(workbook)
            val subHeaderStyle = createSubHeaderStyle(workbook)
            val wrapStyle = createWrapStyle(workbook)

            val lookupsSheet = workbook.createSheet(LOOKUPS_SHEET)
            populateLookupsSheet(lookupsSheet, topics)
            workbook.setSheetHidden(workbook.getSheetIndex(lookupsSheet), true)

            val questionsSheet = workbook.createSheet(QUESTIONS_SHEET)
            populateQuestionsSheet(questionsSheet, headerStyle, topics.size)

            val instructionsSheet = workbook.createSheet(INSTRUCTIONS_SHEET)
            populateInstructionsSheet(instructionsSheet, levelId, levelName, headerStyle, subHeaderStyle, wrapStyle)

            ByteArrayOutputStream().use { out ->
                workbook.write(out)
                return out.toByteArray()
            }
        }
    }

    private fun populateLookupsSheet(sheet: XSSFSheet, topics: List<QuestionTopic>) {
        val header = sheet.createRow(0)
        header.createCell(0).setCellValue("question_type")
        header.createCell(1).setCellValue("difficulty")
        header.createCell(2).setCellValue("topic")
        header.createCell(3).setCellValue("boolean")

        val types = QuestionType.entries
        val difficulties = QuestionDifficulty.entries
        val booleans = listOf("TRUE", "FALSE")
        val maxRows = maxOf(types.size, difficulties.size, topics.size, booleans.size)

        for (index in 0 until maxRows) {
            val row = sheet.createRow(index + 1)
            if (index < types.size) {
                row.createCell(0).setCellValue(types[index].name)
            }
            if (index < difficulties.size) {
                row.createCell(1).setCellValue(difficulties[index].name)
            }
            if (index < topics.size) {
                row.createCell(2).setCellValue(topics[index].name)
            }
            if (index < booleans.size) {
                row.createCell(3).setCellValue(booleans[index])
            }
        }
    }

    private fun populateQuestionsSheet(
        sheet: XSSFSheet,
        headerStyle: XSSFCellStyle,
        topicCount: Int
    ) {
        val headerRow = sheet.createRow(0)
        HEADERS.forEachIndexed { index, title ->
            val cell = headerRow.createCell(index)
            cell.setCellValue(title)
            cell.cellStyle = headerStyle
            sheet.setColumnWidth(index, COLUMN_WIDTHS[index])
        }
        sheet.createFreezePane(0, 1)

        val helper = XSSFDataValidationHelper(sheet)
        val typeEndRow = QuestionType.entries.size + 1
        addDropdownValidation(
            sheet = sheet,
            helper = helper,
            formula = "=$LOOKUPS_SHEET!\$A\$2:\$A\$$typeEndRow",
            firstCol = 0,
            lastCol = 0,
            strict = true
        )

        val difficultyEndRow = QuestionDifficulty.entries.size + 1
        addDropdownValidation(
            sheet = sheet,
            helper = helper,
            formula = "=$LOOKUPS_SHEET!\$B\$2:\$B\$$difficultyEndRow",
            firstCol = 1,
            lastCol = 1,
            strict = true
        )

        if (topicCount > 0) {
            val topicEndRow = topicCount + 1
            addDropdownValidation(
                sheet = sheet,
                helper = helper,
                formula = "=$LOOKUPS_SHEET!\$C\$2:\$C\$$topicEndRow",
                firstCol = 2,
                lastCol = 2,
                strict = false
            )
        }

        addDropdownValidation(
            sheet = sheet,
            helper = helper,
            formula = "=$LOOKUPS_SHEET!\$D\$2:\$D\$3",
            firstCol = 10,
            lastCol = 15,
            strict = true
        )
    }

    private fun addDropdownValidation(
        sheet: XSSFSheet,
        helper: XSSFDataValidationHelper,
        formula: String,
        firstCol: Int,
        lastCol: Int,
        strict: Boolean
    ) {
        val constraint = helper.createFormulaListConstraint(formula)
        val addressList = CellRangeAddressList(1, MAX_TEMPLATE_ROWS, firstCol, lastCol)
        val validation = helper.createValidation(constraint, addressList)
        validation.suppressDropDownArrow = true
        validation.showErrorBox = strict
        if (!strict) {
            validation.errorStyle = DataValidation.ErrorStyle.INFO
        }
        sheet.addValidationData(validation)
    }

    private fun populateInstructionsSheet(
        sheet: XSSFSheet,
        levelId: Long,
        levelName: String,
        headerStyle: XSSFCellStyle,
        subHeaderStyle: XSSFCellStyle,
        wrapStyle: XSSFCellStyle
    ) {
        sheet.isRightToLeft = true

        val titleRow = sheet.createRow(0)
        val titleCell = titleRow.createCell(0)
        titleCell.setCellValue("دليل استيراد بنك الأسئلة - $levelName (Level #$levelId) | Question Bank Import Guide")
        titleCell.cellStyle = headerStyle

        val guideHeaderRow = sheet.createRow(2)
        listOf("العمود / Column", "الاسم / Header", "الشرح بالعربية", "English Description").forEachIndexed { idx, text ->
            val cell = guideHeaderRow.createCell(idx)
            cell.setCellValue(text)
            cell.cellStyle = subHeaderStyle
        }

        var rowIdx = 3
        COLUMN_GUIDES.forEach { guide ->
            val row = sheet.createRow(rowIdx++)
            guide.forEachIndexed { colIdx, value ->
                val cell = row.createCell(colIdx)
                cell.setCellValue(value)
                cell.cellStyle = wrapStyle
            }
        }

        rowIdx += 1
        val examplesTitleRow = sheet.createRow(rowIdx++)
        val examplesTitleCell = examplesTitleRow.createCell(0)
        examplesTitleCell.setCellValue("أمثلة لجميع أنواع الأسئلة الـ 10 (يمكن نسخها إلى شيت Questions) | Examples for All 10 Question Types")
        examplesTitleCell.cellStyle = headerStyle

        val exampleHeaderRow = sheet.createRow(rowIdx++)
        HEADERS.forEachIndexed { colIdx, title ->
            val cell = exampleHeaderRow.createCell(colIdx)
            cell.setCellValue(title)
            cell.cellStyle = subHeaderStyle
        }

        EXAMPLE_ROWS.forEach { example ->
            val row = sheet.createRow(rowIdx++)
            example.forEachIndexed { colIdx, value ->
                val cell = row.createCell(colIdx)
                cell.setCellValue(value)
                cell.cellStyle = wrapStyle
            }
        }

        HEADERS.indices.forEach { colIdx ->
            sheet.setColumnWidth(colIdx, maxOf(COLUMN_WIDTHS[colIdx], 22 * 256))
        }
        sheet.setColumnWidth(2, 42 * 256)
        sheet.setColumnWidth(3, 42 * 256)
    }

    private fun createHeaderStyle(workbook: XSSFWorkbook): XSSFCellStyle {
        val font = workbook.createFont().apply {
            bold = true
            color = IndexedColors.WHITE.index
        }
        return workbook.createCellStyle().apply {
            setFont(font)
            fillForegroundColor = IndexedColors.DARK_BLUE.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            alignment = HorizontalAlignment.CENTER
            borderBottom = BorderStyle.THIN
        }
    }

    private fun createSubHeaderStyle(workbook: XSSFWorkbook): XSSFCellStyle {
        val font = workbook.createFont().apply {
            bold = true
        }
        return workbook.createCellStyle().apply {
            setFont(font)
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            borderBottom = BorderStyle.THIN
        }
    }

    private fun createWrapStyle(workbook: XSSFWorkbook): XSSFCellStyle {
        return workbook.createCellStyle().apply {
            wrapText = true
        }
    }

    companion object {
        const val QUESTIONS_SHEET = "Questions"
        const val INSTRUCTIONS_SHEET = "Instructions & Examples"
        const val LOOKUPS_SHEET = "_Lookups"
        private const val MAX_TEMPLATE_ROWS = 500

        val HEADERS = listOf(
            "question_type",
            "difficulty",
            "topic",
            "lesson_number",
            "lesson_title",
            "question_text",
            "base_points",
            "hint",
            "options_or_pairs",
            "correct_answer",
            "auto_graded",
            "allow_partial_credit",
            "shuffle_options",
            "normalize_arabic",
            "normalize_coptic",
            "case_sensitive",
            "allowed_file_types",
            "max_audio_seconds"
        )

        private val COLUMN_WIDTHS = listOf(
            26 * 256,
            14 * 256,
            24 * 256,
            15 * 256,
            22 * 256,
            44 * 256,
            13 * 256,
            24 * 256,
            40 * 256,
            32 * 256,
            14 * 256,
            18 * 256,
            15 * 256,
            17 * 256,
            17 * 256,
            15 * 256,
            20 * 256,
            18 * 256
        )

        private val COLUMN_GUIDES = listOf(
            listOf("A", "question_type", "مطلوب: نوع السؤال من القائمة المنسدلة", "Required: QuestionType enum value from dropdown"),
            listOf("B", "difficulty", "مطلوب: EASY أو MEDIUM أو HARD", "Required: EASY, MEDIUM, or HARD"),
            listOf("C", "topic", "اختياري: اسم الموضوع (يتم إنشاؤه تلقائياً إذا كان جديداً)", "Optional: Topic name (auto-created if new)"),
            listOf("D", "lesson_number", "اختياري: رقم الدرس (عدد صحيح موجب، يتطلب تحديد موضوع)", "Optional: Positive integer lesson number (requires topic)"),
            listOf("E", "lesson_title", "اختياري: عنوان الدرس عند إنشاء درس جديد", "Optional: Title used when creating a new lesson"),
            listOf("F", "question_text", "مطلوب: نص السؤال (لأسئلة الفراغات استخدم ___ أو {{1}})", "Required: Question text (use ___ or {{1}} for blanks)"),
            listOf("G", "base_points", "مطلوب: الدرجة (أكبر من 0، الافتراضي 1.00)", "Required: Decimal > 0 (defaults to 1.00)"),
            listOf("H", "hint", "اختياري: تلميح للطالب", "Optional: Student hint"),
            listOf("I", "options_or_pairs", "اختيارات مفصولة بـ | أو أزواج توصيل بصيغة أ::ب | ج::د", "Pipe-separated | options or Left::Right pairs for MATCHING"),
            listOf("J", "correct_answer", "اختيار واحد: رقم أو نص؛ متعدد: 1,3؛ صح/خطأ: TRUE/FALSE؛ مقالي قصير: إجابة1|إجابة2؛ فراغات: ف1أ|ف1ب ; ف2أ؛ ترتيب: 2,1,3 أو فارغ", "MCQ_SINGLE: 1-based index or text; MCQ_MULTI: 1,3; TF: TRUE/FALSE; SHORT: a1|a2; FILL: b1a|b1b ; b2a; ORDERING: 2,1,3 or blank"),
            listOf("K", "auto_graded", "اختياري TRUE/FALSE (فعال لـ SHORT_ANSWER و FILL_IN_THE_BLANK)", "Optional TRUE/FALSE (honored for SHORT_ANSWER and FILL_IN_THE_BLANK)"),
            listOf("L", "allow_partial_credit", "اختياري TRUE/FALSE للدرجات الجزئية", "Optional TRUE/FALSE for partial credit"),
            listOf("M", "shuffle_options", "اختياري TRUE/FALSE لخلط الاختيارات (الافتراضي TRUE)", "Optional TRUE/FALSE to shuffle options (default TRUE)"),
            listOf("N", "normalize_arabic", "اختياري TRUE/FALSE لتوحيد الحروف العربية (الافتراضي TRUE)", "Optional TRUE/FALSE for Arabic normalization (default TRUE)"),
            listOf("O", "normalize_coptic", "اختياري TRUE/FALSE لتجاهل التشكيل القبطي (الافتراضي FALSE)", "Optional TRUE/FALSE for Coptic diacritics normalization (default FALSE)"),
            listOf("P", "case_sensitive", "اختياري TRUE/FALSE لحساسية الأحرف (الافتراضي FALSE)", "Optional TRUE/FALSE for case sensitivity (default FALSE)"),
            listOf("Q", "allowed_file_types", "لأسئلة FILE_UPLOAD مثل pdf,jpg,png أو ANY", "For FILE_UPLOAD: e.g. pdf,jpg,png or ANY"),
            listOf("R", "max_audio_seconds", "لأسئلة AUDIO_RECORDING (من 10 إلى 300 ثانية، الافتراضي 120)", "For AUDIO_RECORDING: integer 10..300 (default 120)")
        )

        val EXAMPLE_ROWS = listOf(
            listOf("MULTIPLE_CHOICE_SINGLE", "EASY", "العقيدة", "1", "مقدمة العقيدة", "كم عدد أسرار الكنيسة السبعة؟", "1.00", "اسأل عن الأسرار", "5 | 7 | 3 | 12", "2", "TRUE", "FALSE", "TRUE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("MULTIPLE_CHOICE_MULTI", "MEDIUM", "الطقس", "2", "القداس", "اختر من الآتي أسراراً كنسية:", "2.00", "", "المعمودية | الميرون | الصوم | التوبة", "1,2,4", "TRUE", "TRUE", "TRUE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("TRUE_FALSE", "EASY", "الكتاب المقدس", "1", "البشائر", "إنجيل مرقس هو أقصر الأناجيل الأربعة.", "1.00", "", "", "TRUE", "TRUE", "FALSE", "FALSE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("MATCHING", "MEDIUM", "الألحان", "1", "ألحان الصوم", "صل كل لحن بمناسبته:", "2.00", "", "أبؤرو::دخول البطريرك | كيرياليسون::يا رب ارحم | طاي شوري::المجمرة الذهبية", "", "TRUE", "TRUE", "FALSE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("ORDERING", "MEDIUM", "الطقس", "2", "القداس", "رتب أجزاء القداس الإلهي بالترتيب الصحيح:", "2.00", "", "تقديم الحمل | قراءة الإنجيل | الصلح | التناول", "1,2,3,4", "TRUE", "TRUE", "FALSE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("SHORT_ANSWER", "EASY", "التاريخ الكنسي", "1", "الآباء الرسل", "من هو كاروز الديار المصرية؟", "1.00", "أحد الإنجيليين", "", "مار مرقس | القديس مرقس", "TRUE", "FALSE", "FALSE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("FILL_IN_THE_BLANK", "MEDIUM", "القبطي", "1", "الحروف القبطية", "أول حرف في الأبجدية القبطية هو ___ وآخر حرف هو ___.", "2.00", "", "", "ألفا|Alpha ; أوميجا|Omega", "TRUE", "TRUE", "FALSE", "TRUE", "TRUE", "FALSE", "", ""),
            listOf("ESSAY", "HARD", "العقيدة", "", "", "اشرح بإيجاز عقيدة التجسد الإلهي.", "5.00", "", "", "", "FALSE", "FALSE", "FALSE", "TRUE", "FALSE", "FALSE", "", ""),
            listOf("FILE_UPLOAD", "MEDIUM", "الألحان", "", "", "ارفع صورة لنوتة أو كلمات اللحن.", "3.00", "", "", "", "FALSE", "FALSE", "FALSE", "TRUE", "FALSE", "FALSE", "pdf,jpg,png", ""),
            listOf("AUDIO_RECORDING", "HARD", "الألحان", "", "", "سجل بصوتك لحن إفلوجيمينوس.", "5.00", "", "", "", "FALSE", "FALSE", "FALSE", "TRUE", "FALSE", "FALSE", "", "120")
        )
    }
}
