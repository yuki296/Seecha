<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>아이디 찾기 | 시차</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.8/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-sRIl4kxILFvY47J16cr9ZwB07vP4J8+LH7qKQnuqkuIAvNWLzeN8tE5YBujZqJLB" crossorigin="anonymous">
    <c:url var="themeUrl" value="/assets/theme.css"/>
    <link href="<c:out value='${themeUrl}'/>" rel="stylesheet">
</head>
<body>
<c:url var="loginUrl" value="/auth/login"/>
<c:url var="findIdUrl" value="/auth/find-id"/>
<main class="container page-card" style="max-width: 420px">
    <a class="text-dark" href="<c:out value='${loginUrl}'/>">← 로그인</a>
    <h1 class="mt-4">아이디 찾기</h1>
    <c:choose>
        <c:when test="${not empty foundUsername}">
            <p role="status">회원님의 아이디는 <strong><c:out value="${foundUsername}"/></strong>예요.</p>
            <a class="btn btn-dark w-100" href="<c:out value='${loginUrl}'/>">로그인하기</a>
        </c:when>
        <c:otherwise>
            <p>현재 닉네임과 가입한 계정의 비밀번호를 입력해 주세요.</p>
            <c:if test="${not empty error}">
                <p class="alert alert-danger" role="alert"><c:out value="${error}"/></p>
            </c:if>
            <form method="post" action="<c:out value='${findIdUrl}'/>">
                <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
                <label class="form-label" for="nickname">닉네임</label>
                <input class="form-control mb-3" id="nickname" name="nickname" maxlength="16" required>
                <label class="form-label" for="password">비밀번호</label>
                <input class="form-control mb-4" id="password" name="password" type="password"
                       autocomplete="current-password" required>
                <button class="btn btn-dark w-100">아이디 확인</button>
            </form>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
