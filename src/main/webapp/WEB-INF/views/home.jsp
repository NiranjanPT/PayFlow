<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>PayFlow</title>
    <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.8/dist/css/bootstrap.min.css">
    <%-- c:url adds the context path (/payflow) in front of the link --%>
    <link rel="stylesheet" href="<c:url value='/static/css/payflow.css'/>">
</head>
<body class="bg-light">
<div class="container py-5">
    <div class="card shadow-sm mx-auto payflow-card">
        <div class="card-body text-center">
            <h1 class="h3 mb-3">PayFlow is running</h1>
            <p class="text-muted mb-1">Connected database</p>
            <%-- c:out escapes HTML, which protects against script injection --%>
            <p class="fs-5 fw-semibold"><c:out value="${database}"/></p>
        </div>
    </div>
</div>
</body>
</html>
