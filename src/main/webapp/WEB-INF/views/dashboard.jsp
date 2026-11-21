<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="pageTitle" value="Dashboard"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<%-- The name comes from the session badge, not from account.user: the
     account's user is LAZY and the database session is already closed here. --%>
<h1 class="h3 mb-4">Welcome, <c:out value="${sessionScope.loggedInUser.fullName}"/></h1>

<c:choose>
    <c:when test="${not empty account}">
        <div class="row g-4">
            <div class="col-lg-4">
                <div class="card shadow-sm payflow-card h-100">
                    <div class="card-body">
                        <p class="text-muted mb-1">Your VPA</p>
                        <p class="fs-5 fw-semibold"><c:out value="${account.vpa}"/></p>
                        <p class="text-muted mb-1">Available balance</p>
                        <p class="fs-3 fw-bold">
                            &#8377;<fmt:formatNumber value="${account.balance}" minFractionDigits="2" maxFractionDigits="2"/>
                        </p>
                        <a class="btn btn-primary" href="<c:url value='/transfer'/>">Send money</a>
                    </div>
                </div>
            </div>
            <div class="col-lg-8">
                <div class="card shadow-sm h-100">
                    <div class="card-body">
                        <div class="d-flex justify-content-between align-items-center mb-3">
                            <h2 class="h5 mb-0">Recent transactions</h2>
                            <a class="small" href="<c:url value='/history'/>">View full history</a>
                        </div>
                        <%@ include file="/WEB-INF/views/common/transactions-table.jspf" %>
                    </div>
                </div>
            </div>
        </div>
    </c:when>
    <c:otherwise>
        <div class="alert alert-info payflow-card">
            You are signed in as an administrator. Admins do not hold an account.
        </div>
    </c:otherwise>
</c:choose>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
