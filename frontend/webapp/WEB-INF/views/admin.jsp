<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="ko">
<head>
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>운영 관리 | 시차</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.8/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-sRIl4kxILFvY47J16cr9ZwB07vP4J8+LH7qKQnuqkuIAvNWLzeN8tE5YBujZqJLB" crossorigin="anonymous">
    <c:url var="themeUrl" value="/assets/theme.css"/>
    <link href="<c:out value='${themeUrl}'/>" rel="stylesheet">
</head>
<body>
<main class="container page-card">
    <h1>운영 관리</h1>
    <c:url var="adminUrl" value="/admin"/>
    <h2 class="h4 mt-4">대화 주제</h2>
    <form class="d-flex flex-wrap gap-2 mb-3" method="get" action="<c:out value='${adminUrl}'/>">
        <input class="form-control" name="category" aria-label="카테고리" placeholder="카테고리"
               value="<c:out value='${param.category}'/>">
        <input class="form-control" name="keyword" aria-label="본문 검색" placeholder="본문 검색"
               value="<c:out value='${param.keyword}'/>">
        <button class="btn btn-dark">조회</button>
    </form>
    <c:forEach var="topic" items="${topics}">
        <article class="border rounded p-3 mb-2">
            <strong><c:out value="${topic.category}"/></strong>
            <span><c:out value="${topic.source eq 'manual' ? '수동 등록' : 'Gemini 생성'}"/></span>
            <span class="text-body-secondary"><c:out value="${topic.disabled ? '비활성' : '활성'}"/></span>
            <details class="my-2">
                <summary>4단계 내용 보기</summary>
                <section class="mt-3">
                    <h3 class="h6">1단계 <c:out value="${topic.opening}"/></h3>
                    <p style="white-space: pre-wrap"><c:out value="${topic.scenario}"/></p>
                </section>
                <c:forEach var="step" items="${topic.steps}">
                    <section class="border-top pt-2">
                        <h3 class="h6">${step.number}단계 <c:out value="${step.title}"/></h3>
                        <c:if test="${not empty step.scenario}"><p><c:out value="${step.scenario}"/></p></c:if>
                        <p><strong><c:out value="${step.question}"/></strong></p>
                    </section>
                </c:forEach>
            </details>
            <form method="post" action="<c:out value='${adminUrl}'/>">
                <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
                <input type="hidden" name="id" value="${topic.id}">
                <input type="hidden" name="value" value="<c:out value='${topic.source}'/>">
                <button class="btn btn-outline-dark" name="action" value="${topic.disabled ? 'enable' : 'disable'}">
                    <c:out value="${topic.disabled ? '활성화' : '비활성화'}"/>
                </button>
            </form>
        </article>
    </c:forEach>
    <h2 class="h4 mt-4">메시지 신고</h2>
    <c:if test="${empty reports}"><p>아직 접수된 신고가 없어요.</p></c:if>
    <c:forEach var="report" items="${reports}">
        <article class="border rounded p-3 mb-2">
            <strong><c:out value="${report.nickname}"/></strong>
            <span><c:out value="${report.reason eq 'abuse' ? '욕설·비하' : report.reason eq 'privacy' ? '개인정보 노출' : '기타'}"/></span>
            <p class="my-2"><c:out value="${report.message}"/></p>
            <form class="d-flex gap-2" method="post" action="<c:out value='${adminUrl}'/>">
                <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
                <input type="hidden" name="id" value="${report.id}">
                <select class="form-select" name="value" aria-label="신고 처리 상태">
                    <option value="open" ${report.status eq 'open' ? 'selected' : ''}>접수</option>
                    <option value="reviewed" ${report.status eq 'reviewed' ? 'selected' : ''}>검토 완료</option>
                    <option value="dismissed" ${report.status eq 'dismissed' ? 'selected' : ''}>기각</option>
                </select>
                <button class="btn btn-outline-dark" name="action" value="report">저장</button>
            </form>
        </article>
    </c:forEach>
</main>
</body>
</html>
