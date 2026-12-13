package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.TransactionDao;
import com.payflow.dto.PageResult;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Account;
import com.payflow.exception.HistoryExportLimitException;
import com.payflow.util.CsvUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Writer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/** Read-only statements: dashboard list, paged history, CSV export. */
@Service
public class HistoryService {

    public static final int PAGE_SIZE = 10;
    public static final int RECENT_COUNT = 5;
    /** Safety cap so one export cannot pull millions of rows into memory. */
    public static final int MAX_EXPORT_ROWS = 10_000;

    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AccountDao accountDao;
    private final TransactionDao transactionDao;

    public HistoryService(AccountDao accountDao, TransactionDao transactionDao) {
        this.accountDao = accountDao;
        this.transactionDao = transactionDao;
    }

    /** The last few transactions for the dashboard (no date filter). */
    @Transactional(readOnly = true)
    public List<TransactionView> getRecent(Long userId) {
        return accountDao.findByUserId(userId)
                .map(account -> transactionDao.findHistory(account.getId(), null, null, 0, RECENT_COUNT))
                .orElse(List.of());
    }

    /**
     * One page of history between two dates, both INCLUSIVE.
     * "to = 21 Nov" must include 21 Nov 23:59, so we query createdAt < 22 Nov 00:00.
     */
    @Transactional(readOnly = true)
    public PageResult<TransactionView> getHistoryPage(Long userId, LocalDate from, LocalDate to, int page) {
        Optional<Account> account = accountDao.findByUserId(userId);
        if (account.isEmpty()) {
            return PageResult.empty(PAGE_SIZE);
        }
        Long accountId = account.get().getId();
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        long total = transactionDao.countHistory(accountId, start, end);
        int totalPages = (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE);
        // Keep the page number in range, e.g. a hand-typed ?page=99
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        List<TransactionView> rows = transactionDao.findHistory(accountId, start, end, safePage * PAGE_SIZE, PAGE_SIZE);
        return new PageResult<>(rows, safePage, PAGE_SIZE, total);
    }

    /** Writes the entire result when it fits the export limit. */
    @Transactional(readOnly = true)
    public void writeCsv(Long userId, LocalDate from, LocalDate to, Writer out) throws IOException {
        Optional<Account> account = accountDao.findByUserId(userId);
        List<TransactionView> rows = account.map(value -> transactionDao.findHistory(value.getId(),
                from.atStartOfDay(), to.plusDays(1).atStartOfDay(), 0, MAX_EXPORT_ROWS + 1)).orElse(List.of());
        if (rows.size() > MAX_EXPORT_ROWS) {
            throw new HistoryExportLimitException(MAX_EXPORT_ROWS);
        }

        out.write("Date,Reference ID,Type,From VPA,To VPA,Amount,Status,Remark,Failure reason\r\n");

        String myVpa = account.map(Account::getVpa).orElse(null);
        for (TransactionView row : rows) {
            String line = String.join(",",
                    row.getCreatedAt().format(CSV_DATE),
                    CsvUtils.field(row.getReferenceId()),
                    row.isSentFrom(myVpa) ? "SENT" : "RECEIVED",
                    CsvUtils.field(row.getFromVpa()),
                    CsvUtils.field(row.getToVpa()),
                    row.getAmount().toPlainString(),
                    row.getStatus().name(),
                    CsvUtils.field(row.getRemark()),
                    CsvUtils.field(row.getFailureReason()));
            out.write(line);
            out.write("\r\n"); // CSV standard line ending
        }
    }
}
