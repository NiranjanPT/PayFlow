<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="Daily totals"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<h1 class="h3 mb-1">Daily transfer totals</h1>
<p class="text-muted small mb-4">Successful transfers only, one row per day (SQL GROUP BY).</p>

<c:url var="totalsUrl" value="/admin/daily-totals"/>
<form:form modelAttribute="filter" action="${totalsUrl}" method="get" cssClass="row g-2 align-items-end mb-4">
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
        <button type="submit" class="btn btn-primary">Apply</button>
    </div>
</form:form>

<c:if test="${not empty totals or not empty grandTotal}">
    <div class="card shadow-sm payflow-card payflow-card-wide">
        <div class="card-body">
            <c:choose>
                <c:when test="${empty totals}">
                    <p class="text-muted mb-0">No successful transfers in this period.</p>
                </c:when>
                <c:otherwise>
                    <table class="table table-sm align-middle mb-0">
                        <thead>
                        <tr>
                            <th>Day</th>
                            <th class="text-end">Transfers</th>
                            <th class="text-end">Total amount</th>
                        </tr>
                        </thead>
                        <tbody>
                        <c:forEach var="row" items="${totals}">
                            <tr>
                                <td><c:out value="${row.dayText}"/></td>
                                <td class="text-end"><c:out value="${row.transferCount}"/></td>
                                <td class="text-end">
                                    &#8377;<fmt:formatNumber value="${row.totalAmount}" minFractionDigits="2" maxFractionDigits="2"/>
                                </td>
                            </tr>
                        </c:forEach>
                        </tbody>
                        <tfoot>
                        <tr class="fw-bold">
                            <td>Total</td>
                            <td class="text-end"><c:out value="${grandCount}"/></td>
                            <td class="text-end">
                                &#8377;<fmt:formatNumber value="${grandTotal}" minFractionDigits="2" maxFractionDigits="2"/>
                            </td>
                        </tr>
                        </tfoot>
                    </table>
                </c:otherwise>
            </c:choose>
        </div>
    </div>
</c:if>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
