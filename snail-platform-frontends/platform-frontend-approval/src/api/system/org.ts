/**
 * 组织数据（只读消费）。
 * erp 审批目录暂无组织树端点（仅有 users / roles / org-leaders），当前无视图消费本模块；
 * 保留类型与函数签名，待 erp 开放组织目录后在此接入。
 */

export interface OrgNodeVO {
  orgId: number;
  orgName: string;
  parentId?: number;
  children?: OrgNodeVO[];
}

/** 组织树：erp 侧暂未开放，返回空树（调用方按空态渲染） */
export function getOrgTree(): Promise<OrgNodeVO[]> {
  return Promise.resolve([]);
}
