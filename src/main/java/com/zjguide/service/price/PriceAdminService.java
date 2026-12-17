package com.zjguide.service.price;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.service.price.dto.PriceImportError;
import com.zjguide.service.price.dto.PriceImportResult;
import com.zjguide.service.price.dto.PriceRecordRequest;
import com.zjguide.service.price.dto.PriceRecordView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * 后台报价管理（P03，FR-AD-05）：单条录入、按型号查看、CSV 批量导入。
 *
 * <p>写入一律走 {@link PriceService#recordSnapshot}，平台枚举、价格正数、6 小时时效与硬件存在性
 * 由 P01 统一负责；本类只做输入整形与逐行校验，避免出现第二套报价口径。</p>
 *
 * <p>CSV 是固定六列，解析用一个小状态机（支持引号包裹、字段内逗号、"" 转义、CRLF、UTF-8 BOM），
 * 不引第三方库。</p>
 */
@Service
public class PriceAdminService {

    private static final Logger log = LoggerFactory.getLogger(PriceAdminService.class);

    private static final List<String> PLATFORMS = List.of("JD", "TAOBAO", "PDD");
    private static final List<String> EXPECTED_HEADER =
            List.of("hardwareId", "platform", "price", "shop", "url", "fetchedAt");
    private static final String HEADER_TEXT = String.join(",", EXPECTED_HEADER);

    private static final int MAX_SHOP_LENGTH = 120;
    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_RAW_LENGTH = 200;
    /** 与 price.price DECIMAL(10,2) 对齐，超出会在落库时溢出。 */
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private static final DateTimeFormatter SPACE_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SPACE_DATE_MINUTE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final PriceMapper priceMapper;
    private final HardwareMapper hardwareMapper;
    private final PriceService priceService;

    public PriceAdminService(PriceMapper priceMapper,
                             HardwareMapper hardwareMapper,
                             PriceService priceService) {
        this.priceMapper = priceMapper;
        this.hardwareMapper = hardwareMapper;
        this.priceService = priceService;
    }

    /** 某型号的全部报价快照，采集时间倒序、ID 倒序，含已过期历史。 */
    @Transactional(readOnly = true)
    public List<PriceRecordView> listByHardware(Long hardwareId) {
        if (hardwareId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择型号");
        }
        if (hardwareMapper.selectById(hardwareId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }
        return priceMapper.selectList(new LambdaQueryWrapper<Price>()
                        .eq(Price::getHardwareId, hardwareId)
                        .orderByDesc(Price::getFetchedAt)
                        .orderByDesc(Price::getId))
                .stream()
                .map(this::toView)
                .toList();
    }

    /** 单条录入：校验后交给 P01 写入快照。 */
    @Transactional
    public PriceRecordView record(PriceRecordRequest request) {
        PriceRecordRequest validated = validate(request);
        Price snapshot = priceService.recordSnapshot(
                validated.hardwareId(),
                validated.platform(),
                validated.price(),
                validated.shop(),
                validated.url(),
                validated.fetchedAt());
        return toView(snapshot);
    }

    /**
     * CSV 批量导入：逐行校验，脏行跳过并汇总报错。
     *
     * <p>表头不正确、文件为空、引号未闭合时整份拒绝——这些情况下无法可靠定位后续行；
     * 其余问题只影响所在行，不影响其他行落库。</p>
     */
    @Transactional
    public PriceImportResult importCsv(MultipartFile file) {
        if (file == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择要导入的 CSV 文件");
        }
        if (file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 文件没有内容");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 文件读取失败，请重新选择");
        }

        List<CsvRecord> records = parseCsv(content);
        if (records.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 文件没有内容");
        }
        if (!isExpectedHeader(records.get(0).fields())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 表头不正确，应为：" + HEADER_TEXT);
        }
        if (records.size() == 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 只有表头，没有数据行");
        }

        int total = 0;
        int success = 0;
        List<PriceImportError> errors = new ArrayList<>();
        for (CsvRecord record : records.subList(1, records.size())) {
            total++;
            try {
                PriceRecordRequest request = toRequest(record.fields());
                PriceRecordRequest validated = validate(request);
                priceService.recordSnapshot(validated.hardwareId(), validated.platform(),
                        validated.price(), validated.shop(), validated.url(), validated.fetchedAt());
                success++;
            } catch (BusinessException ex) {
                errors.add(new PriceImportError(record.line(), ex.getMessage(), rawOf(record.fields())));
            }
        }

        log.info("报价 CSV 导入：共 {} 行，成功 {} 行，失败 {} 行", total, success, errors.size());
        return new PriceImportResult(total, success, errors.size(), List.copyOf(errors));
    }

    /** 录入与导入共用的校验与整形。 */
    private PriceRecordRequest validate(PriceRecordRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求内容不能为空");
        }
        Long hardwareId = request.hardwareId();
        if (hardwareId == null || hardwareId <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "hardwareId 必须是正整数");
        }
        if (hardwareMapper.selectById(hardwareId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在：" + hardwareId);
        }

        String platform = request.platform() == null ? "" : request.platform().trim().toUpperCase();
        if (!PLATFORMS.contains(platform)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "platform 只能是 JD / TAOBAO / PDD");
        }

        BigDecimal price = request.price();
        if (price == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "price 不能为空");
        }
        if (price.signum() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "price 必须大于 0");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "price 不能超过 " + MAX_PRICE);
        }

        String shop = trimToNull(request.shop());
        if (shop != null && shop.length() > MAX_SHOP_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "shop 不能超过 " + MAX_SHOP_LENGTH + " 个字符");
        }
        String url = trimToNull(request.url());
        if (url != null && url.length() > MAX_URL_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "url 不能超过 " + MAX_URL_LENGTH + " 个字符");
        }

        LocalDateTime fetchedAt = request.fetchedAt();
        if (fetchedAt != null && fetchedAt.isAfter(LocalDateTime.now().plusMinutes(1))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "采集时间不能晚于当前时间");
        }

        return new PriceRecordRequest(hardwareId, platform,
                price.setScale(2, RoundingMode.HALF_UP), shop, url, fetchedAt);
    }

    /** 把一行 CSV 字段整形为请求对象；格式问题在此转成可读原因。 */
    private PriceRecordRequest toRequest(List<String> fields) {
        if (fields.size() != EXPECTED_HEADER.size()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "列数不正确，期望 " + EXPECTED_HEADER.size() + " 列（" + HEADER_TEXT + "）");
        }
        Long hardwareId;
        try {
            hardwareId = Long.parseLong(fields.get(0).trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "hardwareId 必须是正整数");
        }
        BigDecimal price;
        try {
            price = new BigDecimal(fields.get(2).trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "price 必须是数字");
        }
        return new PriceRecordRequest(hardwareId, fields.get(1), price,
                fields.get(3), fields.get(4), parseFetchedAt(fields.get(5)));
    }

    /** 接受 `yyyy-MM-dd HH:mm:ss`、`yyyy-MM-dd HH:mm` 与 ISO；空白返回 null 由 P01 取当前时间。 */
    private LocalDateTime parseFetchedAt(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            // 继续尝试空格分隔的两种格式
        }
        for (DateTimeFormatter formatter : List.of(SPACE_DATE_TIME, SPACE_DATE_MINUTE)) {
            try {
                return LocalDateTime.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // 尝试下一种
            }
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST,
                "fetchedAt 格式应为 yyyy-MM-dd HH:mm:ss");
    }

    private boolean isExpectedHeader(List<String> fields) {
        if (fields.size() != EXPECTED_HEADER.size()) {
            return false;
        }
        for (int i = 0; i < EXPECTED_HEADER.size(); i++) {
            if (!EXPECTED_HEADER.get(i).equalsIgnoreCase(fields.get(i).trim())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析 CSV 文本。返回记录带起始物理行号；空行（含只有逗号的行）跳过。
     */
    private List<CsvRecord> parseCsv(String content) {
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        List<CsvRecord> records = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        int line = 1;
        int recordLine = 1;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else if (c == '\r') {
                    // CRLF 的 CR 不入字段
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    field.append(c);
                }
                continue;
            }
            switch (c) {
                case '"' -> inQuotes = true;
                case ',' -> {
                    fields.add(field.toString());
                    field.setLength(0);
                }
                case '\r' -> {
                    // CRLF 的 CR 不参与分列
                }
                case '\n' -> {
                    fields.add(field.toString());
                    field.setLength(0);
                    addRecord(records, recordLine, fields);
                    fields = new ArrayList<>();
                    line++;
                    recordLine = line;
                }
                default -> field.append(c);
            }
        }
        if (inQuotes) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 格式错误：存在未闭合的引号");
        }
        if (field.length() > 0 || !fields.isEmpty()) {
            fields.add(field.toString());
            addRecord(records, recordLine, fields);
        }
        return records;
    }

    private void addRecord(List<CsvRecord> records, int line, List<String> fields) {
        boolean blank = fields.stream().allMatch(String::isBlank);
        if (!blank) {
            records.add(new CsvRecord(line, List.copyOf(fields)));
        }
    }

    private String rawOf(List<String> fields) {
        String raw = String.join(",", fields);
        return raw.length() > MAX_RAW_LENGTH ? raw.substring(0, MAX_RAW_LENGTH) + "…" : raw;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private PriceRecordView toView(Price snapshot) {
        boolean expired = snapshot.getExpiresAt() != null
                && LocalDateTime.now().isAfter(snapshot.getExpiresAt());
        return new PriceRecordView(
                snapshot.getId(),
                snapshot.getHardwareId(),
                snapshot.getPlatform(),
                snapshot.getPrice(),
                snapshot.getShop(),
                snapshot.getUrl(),
                snapshot.getFetchedAt(),
                snapshot.getExpiresAt(),
                expired);
    }

    /** 一条 CSV 数据行：起始物理行号 + 字段原文。 */
    private record CsvRecord(int line, List<String> fields) {
    }
}
