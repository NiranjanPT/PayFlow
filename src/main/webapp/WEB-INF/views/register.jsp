<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="Register"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<div class="card shadow-sm mx-auto payflow-card payflow-card-wide">
    <div class="card-body p-4">
        <h1 class="h4 mb-1">Create your PayFlow account</h1>
        <p class="text-muted small mb-4">You get a demo balance of &#8377;10,000 and a VPA like <em>username@payflow</em>.</p>

        <c:url var="registerUrl" value="/register"/>
        <form:form modelAttribute="registrationForm" action="${registerUrl}" method="post">
            <%@ include file="/WEB-INF/views/common/csrf.jspf" %>
            <div class="mb-3">
                <form:label path="username" cssClass="form-label">Username</form:label>
                <form:input path="username" cssClass="form-control" cssErrorClass="form-control is-invalid"
                            autocomplete="username"/>
                <form:errors path="username" cssClass="invalid-feedback"/>
                <div class="form-text">Lowercase letters and digits, 3 to 20 characters.</div>
            </div>
            <div class="mb-3">
                <form:label path="fullName" cssClass="form-label">Full name</form:label>
                <form:input path="fullName" cssClass="form-control" cssErrorClass="form-control is-invalid"
                            autocomplete="name"/>
                <form:errors path="fullName" cssClass="invalid-feedback"/>
            </div>
            <div class="mb-3">
                <form:label path="email" cssClass="form-label">Email</form:label>
                <form:input path="email" type="email" cssClass="form-control" cssErrorClass="form-control is-invalid"
                            autocomplete="email"/>
                <form:errors path="email" cssClass="invalid-feedback"/>
            </div>

            <div class="row">
                <div class="col-sm-6 mb-3">
                    <form:label path="password" cssClass="form-label">Password</form:label>
                    <form:password path="password" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                   autocomplete="new-password"/>
                    <form:errors path="password" cssClass="invalid-feedback"/>
                </div>
                <div class="col-sm-6 mb-3">
                    <form:label path="confirmPassword" cssClass="form-label">Confirm password</form:label>
                    <form:password path="confirmPassword" cssClass="form-control"
                                   cssErrorClass="form-control is-invalid" autocomplete="new-password"/>
                    <form:errors path="confirmPassword" cssClass="invalid-feedback"/>
                </div>
            </div>

            <div class="row">
                <div class="col-sm-6 mb-3">
                    <form:label path="pin" cssClass="form-label">4-digit transaction PIN</form:label>
                    <form:password path="pin" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                   maxlength="4" inputmode="numeric" autocomplete="off"/>
                    <form:errors path="pin" cssClass="invalid-feedback"/>
                </div>
                <div class="col-sm-6 mb-4">
                    <form:label path="confirmPin" cssClass="form-label">Confirm PIN</form:label>
                    <form:password path="confirmPin" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                   maxlength="4" inputmode="numeric" autocomplete="off"/>
                    <form:errors path="confirmPin" cssClass="invalid-feedback"/>
                </div>
            </div>

            <button type="submit" class="btn btn-primary w-100">Register</button>
        </form:form>

        <p class="text-center mt-3 mb-0 small">
            Already registered? <a href="<c:url value='/login'/>">Log in</a>
        </p>
    </div>
</div>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
