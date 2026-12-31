package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Revenue;
import com.thoeun.agriculture.repository.RevenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Keeps a Revenue record in step with money received (an invoice payment). */
@Service
@RequiredArgsConstructor
public class RevenueLinker {

    private final RevenueRepository revenue;

    public Long sync(Long revenueId, Farm farm, BigDecimal amount, LocalDate date, String description) {
        Revenue record = revenueId == null ? new Revenue() : revenue.findById(revenueId).orElseGet(Revenue::new);
        record.setFarm(farm);
        record.setProductName(description.length() > 100 ? description.substring(0, 100) : description);
        record.setRevenueAmount(amount);
        record.setRevenueDate(date);
        return revenue.save(record).getRevenueId();
    }

    public void remove(Long revenueId) {
        if (revenueId != null) {
            revenue.findById(revenueId).ifPresent(revenue::delete);
        }
    }
}
