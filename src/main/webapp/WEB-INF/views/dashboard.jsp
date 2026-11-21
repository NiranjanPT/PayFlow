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
        <div class="card shadow-sm payflow-card">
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
    </c:when>
    <c:otherwise>
        <div class="alert alert-info payflow-card">
            You are signed in as an administrator. Admins do not hold an account.
        </div>
    </c:otherwise>
</c:choose>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
