import { createRouter, createWebHistory, type RouteLocationNormalized, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

const LoginView = () => import('@/views/login/LoginView.vue');
const AdminLayout = () => import('@/layouts/AdminLayout.vue');
const HomeView = () => import('@/views/home/HomeView.vue');
const OrgView = () => import('@/views/hrm/OrgView.vue');
const EmployeeView = () => import('@/views/hrm/EmployeeView.vue');
const RoleView = () => import('@/views/iam/RoleView.vue');
const AccountView = () => import('@/views/iam/AccountView.vue');
const ApprovalTaskView = () => import('@/views/approval/ApprovalTaskView.vue');
const ApprovalStartedView = () => import('@/views/approval/ApprovalStartedView.vue');
const ApprovalCcView = () => import('@/views/approval/ApprovalCcView.vue');
const ApprovalNotificationView = () => import('@/views/approval/ApprovalNotificationView.vue');
const ApprovalModelView = () => import('@/views/approval/ApprovalModelView.vue');
const ApprovalDesignerPage = () => import('@/views/approval/designer/DesignerPage.vue');
const ApprovalInstanceDetailView = () => import('@/views/approval/ApprovalInstanceDetailView.vue');
const ApprovalAdminView = () => import('@/views/approval/ApprovalAdminView.vue');
const ChangePasswordView = () => import('@/views/login/ChangePasswordView.vue');
const ForbiddenView = () => import('@/views/error/ForbiddenView.vue');
const NotFoundView = () => import('@/views/error/NotFoundView.vue');

/**
 * 静态路由 = 登录 + 布局 + 首页兜底；业务路由由 /menus/my 下发动态注册（design §6.5 / 菜单管理详细设计）。
 * 菜单树不可用（权限空 / 后端未建菜单）时保留静态注册的页面，保证演示可用。
 */
const staticRoutes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
  { path: '/change-password', name: 'change-password', component: ChangePasswordView, meta: { titleKey: 'changePwd.title' } },
  { path: '/403', name: 'forbidden', component: ForbiddenView, meta: { public: true } },
  { path: '/404', name: 'not-found', component: NotFoundView, meta: { public: true } },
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
      { path: 'approval/todo', name: 'approval-todo', component: ApprovalTaskView, meta: { menuKey: 'approvalTodo', titleKey: 'menu.approvalTodo', icon: 'Finished', permission: 'erp:approval:task:read' } },
      { path: 'approval/done', name: 'approval-done', component: ApprovalTaskView, meta: { menuKey: 'approvalDone', titleKey: 'menu.approvalDone', icon: 'CircleCheck', permission: 'erp:approval:task:read' } },
      { path: 'approval/started', name: 'approval-started', component: ApprovalStartedView, meta: { menuKey: 'approvalStarted', titleKey: 'menu.approvalStarted', icon: 'Promotion', permission: 'erp:approval:instance:read' } },
      { path: 'approval/cc', name: 'approval-cc', component: ApprovalCcView, meta: { menuKey: 'approvalCc', titleKey: 'menu.approvalCc', icon: 'Document' } },
      { path: 'approval/notifications', name: 'approval-notifications', component: ApprovalNotificationView, meta: { menuKey: 'approvalNotifications', titleKey: 'menu.approvalNotifications', icon: 'Bell' } },
      { path: 'approval/models', name: 'approval-models', component: ApprovalModelView, meta: { menuKey: 'approvalModels', titleKey: 'menu.approvalModels', icon: 'Share', permission: 'erp:approval:model:list' } },
      { path: 'approval/designer/:modelId?', name: 'approval-designer', component: ApprovalDesignerPage, meta: { titleKey: 'menu.approvalDesigner', permission: 'erp:approval:model:list' } },
      { path: 'approval/instances/:id', name: 'approval-instance-detail', component: ApprovalInstanceDetailView, meta: { titleKey: 'menu.approvalInstanceDetail', permission: 'erp:approval:instance:read' } },
      { path: 'approval/admin', name: 'approval-admin', component: ApprovalAdminView, meta: { menuKey: 'approvalAdmin', titleKey: 'menu.approvalAdmin', icon: 'Setting' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/404' },
];

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes,
});

/** 强改密时的统一落点，并尽量保留原目标地址供改密后返回。 */
const forcePasswordTarget = (to: RouteLocationNormalized) => {
  if (to.path === '/change-password') return true;
  const queryRedirect = typeof to.query.redirect === 'string' ? to.query.redirect : '';
  const redirect = queryRedirect || (to.path !== '/login' ? to.fullPath : '');
  return { path: '/change-password', query: redirect ? { redirect } : {} };
};

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public) {
    const ssoCallback = to.path === '/login'
      && typeof to.query.code === 'string'
      && typeof to.query.state === 'string';
    if (!auth.isLoggedIn || ssoCallback) return true;
    // 403/404 为纯公共提示页，始终放行，不参与登录态与权限判断。
    if (to.path === '/403' || to.path === '/404') return true;
    // 已登录访问登录页：先确保强改密不可绕过，再回到首页。
    if (!auth.me) {
      try {
        await auth.fetchMe();
      } catch {
        auth.clear();
        return true;
      }
    }
    if (auth.forcePasswordChange) return forcePasswordTarget(to);
    return to.path === '/login' ? { path: '/home' } : true;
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
  // 后端持久化的强改密标记优先于所有受保护页面，刷新/路由跳转均不可绕过。
  if (auth.forcePasswordChange) return forcePasswordTarget(to);
  if (to.path === '/change-password') return { path: '/home' };
  // 按后端下发的权限码拦截无权页面；`*` 通配权限由 store.has 处理。
  const required = to.meta.permission;
  if (typeof required === 'string' && !auth.has(required)) {
    return { path: '/403', query: { from: to.fullPath } };
  }
  return true;
});

export default router;
