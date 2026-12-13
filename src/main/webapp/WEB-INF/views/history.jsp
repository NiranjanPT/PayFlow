<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="History"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<h1 class="h3 mb-4">Transaction history</h1>

<%-- method="get": the filter ends up in the URL (?from=...&to=...) --%>
<c:url var="historyUrl" value="/history"/>
<form:form modelAttribute="filter" action="${historyUrl}" method="get" cssClass="row g-2 align-items-end mb-4">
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
    <div class="col-sm-4 col-md-6 d-flex gap-2">
        <button type="submit" class="btn btn-primary">Apply</button>
        <c:if test="${not empty page and page.totalElements le maxExportRows}">
            <%-- c:param URL-encodes each value --%>
            <c:url var="csvUrl" value="/history/export">
                <c:param name="from" value="${filter.from}"/>
                <c:param name="to" value="${filter.to}"/>
            </c:url>
            <a class="btn btn-outline-secondary" href="${csvUrl}">Download CSV</a>
        </c:if>
    </div>
</form:form>

<c:if test="${not empty page and page.totalElements gt maxExportRows}">
    <p class="form-text">Choose a shorter date range to download up to <fmt:formatNumber value="${maxExportRows}"/> transactions.</p>
</c:if>

<c:if test="${not empty page}">
    <div class="card shadow-sm">
        <div class="card-body">
            <c:set var="transactions" value="${page.content}"/>
            <%@ include file="/WEB-INF/views/common/transactions-table.jspf" %>
        </div>
    </div>

    <c:if test="${page.totalPages > 1}">
        <c:url var="previousUrl" value="/history">
            <c:param name="from" value="${filter.from}"/>
            <c:param name="to" value="${filter.to}"/>
            <c:param name="page" value="${page.number - 1}"/>
        </c:url>
        <c:url var="nextUrl" value="/history">
            <c:param name="from" value="${filter.from}"/>
            <c:param name="to" value="${filter.to}"/>
            <c:param name="page" value="${page.number + 1}"/>
        </c:url>
        <nav class="d-flex justify-content-between align-items-center mt-3" aria-label="History pages">
            <a class="btn btn-sm btn-outline-primary ${page.first ? 'disabled' : ''}" href="${previousUrl}">&laquo; Newer</a>
            <span class="small text-muted">
                Page ${page.number + 1} of ${page.totalPages} (${page.totalElements} transactions)
            </span>
            <a class="btn btn-sm btn-outline-primary ${page.last ? 'disabled' : ''}" href="${nextUrl}">Older &raquo;</a>
        </nav>
    </c:if>
</c:if>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
