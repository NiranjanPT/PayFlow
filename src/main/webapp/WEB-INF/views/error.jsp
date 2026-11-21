<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- Rendered by GlobalExceptionHandler for 400/403/404/405/500.
     Shows a calm message only; the technical details are in the server log. --%>
<c:set var="pageTitle" value="${title}"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<div class="card shadow-sm mx-auto payflow-card text-center">
    <div class="card-body p-5">
        <p class="display-4 fw-bold text-primary mb-2"><c:out value="${statusCode}"/></p>
        <h1 class="h4 mb-3"><c:out value="${title}"/></h1>
        <p class="text-muted"><c:out value="${message}"/></p>
        <c:choose>
            <c:when test="${not empty sessionScope.loggedInUser}">
                <a class="btn btn-primary mt-2" href="<c:url value='/dashboard'/>">Go to my home page</a>
            </c:when>
            <c:otherwise>
                <a class="btn btn-primary mt-2" href="<c:url value='/login'/>">Go to log in</a>
            </c:otherwise>
        </c:choose>
    </div>
</div>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
