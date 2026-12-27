/** 全局 UI 配置 —— 设计文档 §3.4/§8；页面禁止散落写死颜色与尺寸。 */

export interface UiConfig {
  brand: string;
  componentSize: 'large' | 'default' | 'small';
  defaultLocale: 'zh-CN' | 'en-US';
  supportedLocales: Array<'zh-CN' | 'en-US'>;
  pagination: {
    pageSizes: number[];
    pageSize: number;
    layout: string;
  };
}

export const UI_CONFIG: UiConfig = {
  brand: 'Snail Platform ERP',
  componentSize: 'default',
  defaultLocale: 'zh-CN',
  supportedLocales: ['zh-CN', 'en-US'],
  pagination: {
    pageSizes: [10, 20, 50],
    pageSize: 10,
    layout: 'total, sizes, prev, pager, next, jumper',
  },
};
