package com.payflow.form;

/** The admin's transaction filter: the date range plus "show only flagged". */
public class AdminTransactionFilter extends HistoryFilter {

    private boolean flaggedOnly;

    public boolean isFlaggedOnly() {
        return flaggedOnly;
    }

    public void setFlaggedOnly(boolean flaggedOnly) {
        this.flaggedOnly = flaggedOnly;
    }
}
