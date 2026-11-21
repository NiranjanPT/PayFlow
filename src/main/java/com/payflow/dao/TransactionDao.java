package com.payflow.dao;

import com.payflow.entity.Transaction;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface TransactionDao {

    void save(Transaction transaction);

    /** Total of this user's SUCCESSFUL outgoing transfers since the given time. */
    BigDecimal sumSentByUserSince(Long userId, LocalDateTime since);
}
