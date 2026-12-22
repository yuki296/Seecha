<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>내 프로필 | 시차</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.8/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-sRIl4kxILFvY47J16cr9ZwB07vP4J8+LH7qKQnuqkuIAvNWLzeN8tE5YBujZqJLB" crossorigin="anonymous">
    <c:url var="themeUrl" value="/assets/theme.css"/>
    <link href="<c:out value='${themeUrl}'/>" rel="stylesheet">
</head>
<body>
<c:url var="homeUrl" value="/"/>
<main class="container page-card" style="max-width: 420px">
    <a class="text-dark" href="<c:out value='${homeUrl}'/>">← 홈</a>
    <header class="profile-card-heading mt-4">
        <p>내 프로필</p>
        <h1><c:out value="${empty nickname ? '닉네임 미설정' : nickname}"/></h1>
    </header>
    <c:url var="profileUrl" value="/profile"/>
    <c:url var="perspectivesUrl" value="/perspectives"/>
    <c:url var="logoutUrl" value="/auth/logout"/>
    <c:url var="nicknameUrl" value="/account/nickname"/>
    <details class="profile-nickname mt-3"<c:if test="${not empty nicknameError}"> open</c:if>>
        <summary>닉네임 수정</summary>
        <form class="mt-3" method="post" action="<c:out value='${nicknameUrl}'/>">
            <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
            <label class="form-label" for="nickname">채팅 닉네임</label>
            <input class="form-control" id="nickname" name="nickname" required minlength="1"
                   maxlength="16" value="<c:out value='${empty nicknameError ? nickname : nicknameInput}'/>">
            <c:if test="${not empty nicknameError}"><p class="text-danger" role="alert"><c:out value="${nicknameError}"/></p></c:if>
            <button class="btn btn-outline-dark mt-2">닉네임 저장</button>
        </form>
    </details>
    <h2 class="h5 mt-4">내 매칭 프로필</h2>
    <dl class="profile-card-fields mt-3">
        <dt>만 나이</dt>
        <dd><c:out value="${empty ageLabel ? '미입력' : ageLabel}"/></dd>
        <dt>어릴 적 성장 지역</dt>
        <dd><c:out value="${empty profile.childhoodRegion ? '미입력' : profile.childhoodRegion}"/></dd>
        <dt>현재 생활 단계</dt>
        <dd><c:out value="${empty profile.lifeStage ? '미입력' : profile.lifeStage}"/></dd>
        <dt>MBTI</dt>
        <dd><c:out value="${empty profile.mbti ? '미입력' : profile.mbti}"/></dd>
        <dt>전공·직무 분야</dt>
        <dd><c:out value="${empty profile.field ? '미입력' : profile.field}"/></dd>
    </dl>
    <a class="btn btn-dark w-100 mb-3" href="<c:out value='${profileUrl}'/>">프로필 수정</a>
    <a class="btn btn-outline-dark w-100 mb-3" href="<c:out value='${perspectivesUrl}'/>">내 관점 기록</a>
    <form method="post" action="<c:out value='${logoutUrl}'/>">
        <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
        <button class="btn btn-outline-dark w-100">로그아웃</button>
    </form>
</main>
</body>
</html>
