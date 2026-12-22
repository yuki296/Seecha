<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>내 관점 기록 | 시차</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.8/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-sRIl4kxILFvY47J16cr9ZwB07vP4J8+LH7qKQnuqkuIAvNWLzeN8tE5YBujZqJLB" crossorigin="anonymous">
    <c:url var="themeUrl" value="/assets/theme.css"/>
    <link href="<c:out value='${themeUrl}'/>" rel="stylesheet">
</head>
<body>
<main class="container page-card" style="max-width: 720px">
    <c:url var="notesUrl" value="/perspectives"/>
    <c:url var="backUrl" value="${returnToRoom ? '/room' : historyView ? '/mypage' : '/perspectives'}"/>
    <a class="text-dark" href="<c:out value='${backUrl}'/>">← <c:out value="${returnToRoom ? '채팅방으로 돌아가기' : historyView ? '내 프로필' : '기록 목록'}"/></a>
    <header class="profile-card-heading mt-3 mb-4">
        <h1>내 관점 기록</h1>
        <p class="mt-2 mb-0">나만 볼 수 있는 기록이에요. 생각이 그대로여도 괜찮아요.</p>
    </header>
    <c:if test="${currentStep gt 0}">
        <c:url var="presenceScript" value="/assets/perspectives.js"/>
        <script defer src="<c:out value='${presenceScript}'/>"></script>
    </c:if>
    <c:if test="${historyView}">
        <c:if test="${empty history}"><p>아직 저장한 기록이 없어요.</p></c:if>
        <ul>
            <c:forEach var="entry" items="${history}">
                <c:url var="entryUrl" value="/perspectives"><c:param name="conversation" value="${entry.conversation}"/></c:url>
                <li><a href="<c:out value='${entryUrl}'/>"><c:out value="${entry.date}"/> 관점 기록</a></li>
            </c:forEach>
        </ul>
    </c:if>
    <c:if test="${not historyView and currentStep eq 0}">
        <div class="row g-3 mb-4">
            <section class="col-12 col-sm-6"><h2 class="h5">첫 단계</h2>
                <p style="white-space: pre-wrap"><c:out value="${ownNotes['1']}" default="작성한 기록이 없어요."/></p>
            </section>
            <section class="col-12 col-sm-6"><h2 class="h5">마지막 단계</h2>
                <p style="white-space: pre-wrap"><c:out value="${ownNotes['4']}" default="작성한 기록이 없어요."/></p>
            </section>
        </div>
    </c:if>
    <c:forEach var="step" begin="1" end="4">
        <c:if test="${step eq currentStep or not empty ownNotes[step.toString()]}">
            <form class="perspective-entry mb-3" method="post" action="<c:out value='${notesUrl}'/>">
                <input type="hidden" name="token" value="<c:out value='${sessionScope.accountFormToken}'/>">
                <input type="hidden" name="conversation" value="<c:out value='${conversation}'/>">
                <input type="hidden" name="step" value="${step}">
                <label class="form-label" for="note-${step}">${step}단계에서 든 생각</label>
                <textarea class="form-control mb-2" id="note-${step}" name="note" rows="4"
                          maxlength="1500" required><c:out value="${ownNotes[step.toString()]}"/></textarea>
                <button class="btn btn-dark" name="action" value="save">저장</button>
                <c:if test="${not empty ownNotes[step.toString()]}">
                    <button class="btn btn-outline-dark" name="action" value="delete" formnovalidate>삭제</button>
                </c:if>
            </form>
        </c:if>
    </c:forEach>
</main>
</body>
</html>
