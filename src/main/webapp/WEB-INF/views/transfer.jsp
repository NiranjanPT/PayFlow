<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<c:set var="pageTitle" value="Send money"/>
<%@ include file="/WEB-INF/views/common/header.jspf" %>

<div class="row g-4">
    <div class="col-lg-7">
        <div class="card shadow-sm payflow-card payflow-card-wide">
            <div class="card-body p-4">
                <h1 class="h4 mb-4">Send money</h1>

                <c:url var="transferUrl" value="/transfer"/>
                <form:form modelAttribute="transferForm" action="${transferUrl}" method="post" id="transferForm">
                    <%@ include file="/WEB-INF/views/common/csrf.jspf" %>
                    <form:hidden path="requestKey" htmlEscape="true"/>
                    <div class="mb-3">
                        <form:label path="payeeVpa" cssClass="form-label">Payee VPA</form:label>
                        <form:input path="payeeVpa" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                    placeholder="friend@payflow" autocomplete="off"/>
                        <form:errors path="payeeVpa" cssClass="invalid-feedback"/>
                    </div>
                    <div class="mb-3">
                        <form:label path="amount" cssClass="form-label">Amount (&#8377;)</form:label>
                        <form:input path="amount" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                    inputmode="decimal" placeholder="500.00" autocomplete="off"/>
                        <form:errors path="amount" cssClass="invalid-feedback"/>
                    </div>
                    <div class="mb-3">
                        <form:label path="remark" cssClass="form-label">Remark (optional)</form:label>
                        <form:input path="remark" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                    maxlength="100" placeholder="Dinner, rent, ..."/>
                        <form:errors path="remark" cssClass="invalid-feedback"/>
                    </div>
                    <div class="mb-4">
                        <form:label path="pin" cssClass="form-label">Transaction PIN</form:label>
                        <%-- form:password never sends the PIN back to the browser --%>
                        <form:password path="pin" cssClass="form-control" cssErrorClass="form-control is-invalid"
                                       maxlength="4" inputmode="numeric" autocomplete="off"/>
                        <form:errors path="pin" cssClass="invalid-feedback"/>
                    </div>
                    <button type="submit" class="btn btn-primary w-100" id="sendButton">Send money</button>
                </form:form>
            </div>
        </div>
    </div>

    <div class="col-lg-5">
        <div class="card shadow-sm">
            <div class="card-body">
                <p class="text-muted mb-1">From</p>
                <p class="fw-semibold"><c:out value="${account.vpa}"/></p>
                <p class="text-muted mb-1">Available balance</p>
                <p class="fs-4 fw-bold">
                    &#8377;<fmt:formatNumber value="${account.balance}" minFractionDigits="2" maxFractionDigits="2"/>
                </p>
                <p class="small text-muted mb-0">
                    Daily sending limit: &#8377;<fmt:formatNumber value="${dailyLimit}" maxFractionDigits="0"/>
                </p>
            </div>
        </div>
    </div>
</div>

<script>
    // Stop an accidental double-click from submitting the payment twice.
    document.getElementById('transferForm').addEventListener('submit', function () {
        var button = document.getElementById('sendButton');
        button.disabled = true;
        button.textContent = 'Sending...';
    });
</script>

<%@ include file="/WEB-INF/views/common/footer.jspf" %>
