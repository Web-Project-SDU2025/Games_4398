import { defineStore } from "pinia";
import { getStore } from "../services/storeServ.js";
import { useAppStore } from "./app.js";

export const useWalletStore = defineStore("blockcoinWallet", {
  // 只显示后端余额，账户切换时重新读取
  state: function walletState() {
    return {
      owner: "",
      balance: null,
      history: [],
      games: [],
      initialBalance: 0,
      notice: "",
      pending: null,
    };
  },
  actions: {
    // 清空旧账户显示，后端持久余额保持原值
    reset: function resetWallet() {
      this.balance = null;
      this.history = [];
      this.games = [];
      this.initialBalance = 0;
      this.notice = "";
      this.pending = null;
    },
    // 相同账户的同时刷新共用请求，迟到响应按令牌丢弃
    refresh: async function refreshWallet() {
      const token = useAppStore().userInfo.token;
      if (this.owner !== token) {
        this.reset();
        this.owner = token;
      }
      if (this.pending) {
        return this.pending;
      }
      const task = this.read(token);
      this.pending = task;
      try {
        return await task;
      } finally {
        if (this.owner === token) {
          this.pending = null;
        }
      }
    },
    // 网络失败保留已有余额，返回数据只写回同一账户
    read: async function readWallet(token) {
      try {
        const result = await getStore();
        if (token !== useAppStore().userInfo.token) {
          return;
        }
        if (result.code !== 0) {
          throw new Error(result.msg);
        }
        const wallet = result.data;
        if (!wallet || !Number.isSafeInteger(wallet.balance) || !Array.isArray(wallet.games) || !Array.isArray(wallet.history)) {
          throw new Error("字块币账户数据不完整，请重试");
        }
        for (const game of wallet.games) {
          if (!game || typeof game.name !== "string") {
            throw new Error("游戏资料格式不正确");
          }
        }
        for (const entry of wallet.history) {
          if (!entry || !Number.isFinite(entry.amount)) {
            throw new Error("字块币流水格式不正确");
          }
        }
        this.balance = wallet.balance;
        this.games = result.data.games;
        this.history = result.data.history;
        this.initialBalance = result.data.initialBalance;
        this.notice = "";
      } catch (error) {
        if (token === useAppStore().userInfo.token) {
          this.notice = error.message || "字块币账户暂时无法读取";
        }
      }
    },
  },
});
