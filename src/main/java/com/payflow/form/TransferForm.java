package com.payflow.form;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * The "Send money" form. Validation here catches typing mistakes before the
 * service runs; TransferService re-checks the business rules anyway, because
 * a service must never trust its caller.
 */
public class TransferForm {

    @NotNull(message = "Reload the payment form and try again")
    private UUID requestKey;

    @NotBlank(message = "Enter the payee's VPA")
    @Size(max = 50, message = "VPA is too long")
    private String payeeVpa;

    @NotNull(message = "Enter an amount")
    @DecimalMin(value = "0.01", message = "Amount must be at least ₹0.01")
    @Digits(integer = 13, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal amount;

    @Size(max = 100, message = "Remark can be at most 100 characters")
    private String remark;

    @NotBlank(message = "Enter your 4-digit PIN")
    @Pattern(regexp = "^\\d{4}$", message = "PIN must be exactly 4 digits")
    private String pin;

    public UUID getRequestKey() {
        return requestKey;
    }

    public void setRequestKey(UUID requestKey) {
        this.requestKey = requestKey;
    }

    public String getPayeeVpa() {
        return payeeVpa;
    }

    public void setPayeeVpa(String payeeVpa) {
        this.payeeVpa = payeeVpa;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getPin() {
        return pin;
    }

    public void setPin(String pin) {
        this.pin = pin;
    }
}
