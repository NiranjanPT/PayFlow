<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="All transactions"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<h1 class="h3 mb-4">All transactions</h1>

<c:url var="listUrl" value="/admin/transactions"/>
<form:form modelAttribute="filter" action="${listUrl}" method="get" cssClass="row g-2 align-items-end mb-4">
    <div class="col-sm-4 col-md-3">
        <form:label path="from" cssClass="form-label small">From</form:label>
        <form:input path="from" type="date" cssClass="form-control" cssErrorClass="form-control is-invalid"/>
        <form:errors path="from" cssClass="invalid-feedback"/>
    </div>
    <div class="col-sm-4 col-md-3">
        <form:label path="to" cssClass="form-label small">To</form:label>
        <form:input path="to" type="date" cssClass="form-control" cssErrorClass="form-control is-invalid"/>
        <form:errors path="to" cssClass="invalid-feedback"/>
    </div>
    <div class="col-sm-4 col-md-3">
        <div class="form-check mb-2">
            <%-- form:checkbox also writes a hidden "_flaggedOnly" field, so Spring can
                 tell "unticked" (false) apart from "not sent at all". --%>
            <form:checkbox path="flaggedOnly" cssClass="form-check-input" id="flaggedOnly"/>
            <label class="form-check-label" for="flaggedOnly">Flagged only</label>
        </div>
    </div>
    <div class="col-md-3">
        <button type="submit" class="btn btn-primary">Apply</button>
    </div>
</form:form>

<c:if test="${not empty page}">
    <div class="card shadow-sm">
        <div class="card-body">
            <c:choose>
                <c:when test="${empty page.content}">
                    <p class="text-muted mb-0">No transactions match this filter.</p>
                </c:when>
                <c:otherwise>
                    <div class="table-responsive">
                        <table class="table table-sm align-middle mb-0">
                            <thead>
                            <tr>
                                <th>Date</th>
                                <th>Reference</th>
                                <th>From</th>
                                <th>To</th>
                                <th class="text-end">Amount</th>
                                <th>Status</th>
                                <th>Suspicious?</th>
                            </tr>
                            </thead>
                            <tbody>
                            <c:forEach var="tx" items="${page.content}">
                                <tr class="${tx.flagged ? 'table-warning' : ''}">
                                    <td class="small text-nowrap"><c:out value="${tx.createdAtText}"/></td>
                                    <td class="small font-monospace"><c:out value="${tx.referenceId}"/></td>
                                    <td class="small"><c:out value="${tx.fromVpa}"/></td>
                                    <td class="small"><c:out value="${empty tx.toVpa ? '(unknown VPA)' : tx.toVpa}"/></td>
                                    <td class="text-end text-nowrap">
                                        &#8377;<fmt:formatNumber value="${tx.amount}" minFractionDigits="2" maxFractionDigits="2"/>
                                    </td>
                                    <td>
                                        <span class="badge ${tx.status eq 'FAILED' ? 'text-bg-secondary' : 'text-bg-success'}"><c:out value="${tx.status}"/></span>
                                        <c:if test="${tx.status eq 'FAILED'}">
                                            <div class="small text-danger"><c:out value="${tx.failureReason}"/></div>
                                        </c:if>
                                    </td>
                                    <td>
                                        <%-- A POST form per row: changing data must never be a plain link (GET).
                                             The hidden filter fields let the controller send us back to this page. --%>
                                        <c:url var="flagUrl" value="/admin/transactions/${tx.id}/flag"/>
                                        <form method="post" action="${flagUrl}" class="m-0">
                                            <%@ include file="/WEB-INF/views/common/csrf.jspf" %>
                                            <input type="hidden" name="flagged" value="${not tx.flagged}">
                                            <input type="hidden" name="from" value="${filter.from}">
                                            <input type="hidden" name="to" value="${filter.to}">
                                            <input type="hidden" name="flaggedOnly" value="${filter.flaggedOnly}">
                                            <input type="hidden" name="page" value="${page.number}">
                                            <c:choose>
                                                <c:when test="${tx.flagged}">
                                                    <button type="submit" class="btn btn-sm btn-outline-secondary">Unflag</button>
                                                </c:when>
                                                <c:otherwise>
                                                    <button type="submit" class="btn btn-sm btn-outline-danger">Flag</button>
                                                </c:otherwise>
                                            </c:choose>
                                        </form>
                                    </td>
                                </tr>
                            </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </c:otherwise>
            </c:choose>
        </div>
    </div>

    <c:if test="${page.totalPages > 1}">
        <c:url var="previousUrl" value="/admin/transactions">
            <c:param name="from" value="${filter.from}"/>
            <c:param name="to" value="${filter.to}"/>
            <c:param name="flaggedOnly" value="${filter.flaggedOnly}"/>
            <c:param name="page" value="${page.number - 1}"/>
        </c:url>
        <c:url var="nextUrl" value="/admin/transactions">
            <c:param name="from" value="${filter.from}"/>
            <c:param name="to" value="${filter.to}"/>
            <c:param name="flaggedOnly" value="${filter.flaggedOnly}"/>
            <c:param name="page" value="${page.number + 1}"/>
        </c:url>
        <nav class="d-flex justify-content-between align-items-center mt-3" aria-label="Transaction pages">
            <a class="btn btn-sm btn-outline-primary ${page.first ? 'disabled' : ''}" href="${previousUrl}">&laquo; Newer</a>
            <span class="small text-muted">
                Page ${page.number + 1} of ${page.totalPages} (${page.totalElements} transactions)
            </span>
            <a class="btn btn-sm btn-outline-primary ${page.last ? 'disabled' : ''}" href="${nextUrl}">Older &raquo;</a>
        </nav>
    </c:if>
</c:if>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
