<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="Log in"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<div class="card shadow-sm mx-auto payflow-card">
    <div class="card-body p-4">
        <h1 class="h4 mb-4">Log in to PayFlow</h1>

        <c:url var="loginUrl" value="/login"/>
        <%-- form:form binds to the "loginForm" model attribute; each form:input
             fills itself from that object and form:errors shows its messages. --%>
        <form:form modelAttribute="loginForm" action="${loginUrl}" method="post">
            <%@ include file="/WEB-INF/views/common/csrf.jspf" %>
            <div class="mb-3">
                <form:label path="username" cssClass="form-label">Username</form:label>
                <form:input path="username" cssClass="form-control" cssErrorClass="form-control is-invalid"
                            autocomplete="username"/>
                <form:errors path="username" cssClass="invalid-feedback"/>
            </div>
            <div class="mb-4">
                <form:label path="password" cssClass="form-label">Password</form:label>
                <form:password path="password" cssClass="form-control" cssErrorClass="form-control is-invalid"
                               autocomplete="current-password"/>
                <form:errors path="password" cssClass="invalid-feedback"/>
            </div>
            <button type="submit" class="btn btn-primary w-100">Log in</button>
        </form:form>

        <p class="text-center mt-3 mb-0 small">
            New here? <a href="<c:url value='/register'/>">Create an account</a>
        </p>
    </div>
</div>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
