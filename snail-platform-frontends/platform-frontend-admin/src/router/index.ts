import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

const LoginView = () => import('@/views/login/LoginView.vue');
const AdminLayout = () => import('@/layouts/AdminLayout.vue');
const HomeView = () => import('@/views/home/HomeView.vue');
const OrgView = () => import('@/views/hrm/OrgView.vue');
const EmployeeView = () => import('@/views/hrm/EmployeeView.vue');
const RoleView = () => import('@/views/iam/RoleView.vue');
const AccountView = () => import('@/views/iam/AccountView.vue');

/**
 * 静态路由 = 登录 + 布局 + 首页兜底；业务路由由 /menus/my 下发动态注册（design §6.5 / 菜单管理详细设计）。
 * 菜单树不可用（权限空 / 后端未建菜单）时保留静态注册的页面，保证演示可用。
 */
const staticRoutes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
  {
    path: '/',
    component: AdminLayout,
    redirect: '/home',
    children: [
      { path: 'home', name: 'home', component: HomeView, meta: { menuKey: 'home', titleKey: 'menu.home', icon: 'HomeFilled' } },
      { path: 'hrm/org', name: 'hrm-org', component: OrgView, meta: { menuKey: 'org', titleKey: 'menu.org', icon: 'OfficeBuilding', permission: 'hrm:org:view' } },
      { path: 'hrm/employee', name: 'hrm-employee', component: EmployeeView, meta: { menuKey: 'employee', titleKey: 'menu.employee', icon: 'User', permission: 'hrm:employee:view' } },
      { path: 'iam/role', name: 'iam-role', component: RoleView, meta: { menuKey: 'role', titleKey: 'menu.role', icon: 'Stamp', permission: 'iam:role:view' } },
      { path: 'iam/account', name: 'iam-account', component: AccountView, meta: { menuKey: 'account', titleKey: 'menu.account', icon: 'Key', permission: 'iam:account:view' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/home' },
];

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes,
});

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public) {
    return auth.isLoggedIn ? { path: '/home' } : true;
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: to.fullPath !== '/' ? { redirect: to.fullPath } : {} };
  }
  if (!auth.me) {
    try {
      await auth.fetchMe();
    } catch {
      auth.clear();
      return { path: '/login' };
    }
  }
  return true;
});

export default router;
