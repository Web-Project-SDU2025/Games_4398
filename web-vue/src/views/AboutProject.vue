<template>
  <section class="game-page project-page">
    <header>
      <h1>4398 游戏运营管理系统</h1>
      <p>第 02 组 · Web 技术实验</p>
    </header>
    <section class="operations-panel">
      <h2>项目展示</h2>
      <div class="operations-links">
        <RouterLink to="/GameCatalog">游戏商城</RouterLink>
        <RouterLink to="/GameLibrary">我的游戏库</RouterLink>
        <RouterLink to="/PetRoom">桌宠小屋</RouterLink>
        <RouterLink to="/AiSupport">Octorange 客服</RouterLink>
      </div>
      <p>管理员维护游戏、账户、订单流水和游玩记录。玩家购买游戏后可从游戏库启动，游玩结果可在记录页查询。</p>
      <img class="project-showcase" src="/images/login-arcade-poster.webp" alt="4398 游戏展厅" />
    </section>
    <section class="operations-panel">
      <h2>团队成员</h2>
      <ul class="project-members">
        <li>张昱晨</li><li>吴易</li><li>张牧</li><li>赵振武</li>
      </ul>
    </section>
  </section>
</template>
