<template>
  <section class="game-page project-page">
    <header>
      <h1>4398 游戏运营管理系统</h1>
      <p>第 02 组 · Web 技术实验</p>
    </header>
    <section class="operations-panel project-overview">
      <div>
      <h2>项目展示</h2>
      <div class="operations-links">
        <RouterLink to="/GameCatalog">游戏商城</RouterLink>
        <RouterLink to="/GameLibrary">我的游戏库</RouterLink>
        <RouterLink to="/PetRoom">桌宠小屋</RouterLink>
        <RouterLink to="/AiSupport">Octorange 客服</RouterLink>
      </div>
      <p>管理员维护游戏、账户、订单流水和游玩记录。玩家购买游戏后可从游戏库启动，游玩结果可在记录页查询。</p>
      </div>
      <img class="project-showcase" src="/images/login-arcade-poster.webp" alt="4398 游戏展厅" />
    </section>
    <section class="operations-panel">
      <h2>团队成员与分工</h2>
      <ul class="project-members">
        <li v-for="member in members" :key="member.name">
          <header><img class="member-avatar" :src="member.avatar" alt="" width="38" height="38" /><h3>{{ member.name }}</h3></header>
          <strong>{{ member.area }}</strong>
          <ul class="member-tasks"><li v-for="task in member.tasks" :key="task">{{ task }}</li></ul>
        </li>
      </ul>
    </section>
  </section>
</template>

<script setup>
// 小组确认的成员分工，按页面展示顺序排列
const members = [
  { name: "张昱晨", avatar: "/images/team/sunflower.png", area: "前端设计与底层框架", tasks: ["完成账号基础信息管理和字块币发放管理", "实现《植物大战僵尸》、AI 客服、公告与反馈功能"] },
  { name: "吴易", avatar: "/images/team/peashooter.png", area: "游戏设计与布局优化", tasks: ["设计《美式八球》和《小丑牌》", "重新设计页面布局，录制项目演示视频"] },
  { name: "张牧", avatar: "/images/team/snow-pea.png", area: "前端样式与接口优化", tasks: ["参与前端页面样式设计", "优化部分后端接口的响应"] },
  { name: "赵振武", avatar: "/images/team/wallnut.png", area: "前端样式与功能测试", tasks: ["参与前端页面样式设计", "测试业务数据的新增、查询、修改和删除功能"] },
];
</script>
