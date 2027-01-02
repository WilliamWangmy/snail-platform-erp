/**
 * 流程模板 API —— 适配 snail-platform-erp 审批模块（/api/approval/templates，只读消费）。
 */
import { http } from '@/utils/request';
import { resolveId, toId } from '@/utils/id';

/** WorkflowTemplateOptionVO 镜像 */
export interface WorkflowTemplateOptionVO {
  templateId: number;
  templateKey: string;
  name: string;
  category?: string;
  remark?: string;
}

type ErpRow = Record<string, unknown>;

/** 上架模板列表（建模型用） */
export function listTemplateOptions(): Promise<WorkflowTemplateOptionVO[]> {
  return http<ErpRow[]>({ url: '/approval/templates', method: 'GET' }).then((rows) =>
    rows.map((row) => ({
      templateId: toId(row.id ?? row.templateId) ?? 0,
      templateKey: String(row.templateKey ?? row.template_key ?? row.id ?? ''),
      name: String(row.name ?? ''),
      category: row.category ? String(row.category) : undefined,
      remark: row.description ? String(row.description) : row.remark ? String(row.remark) : undefined,
    })),
  );
}

/** 模板原文（建模型前预览） */
export function getTemplateXml(templateId: number): Promise<{ xml: string }> {
  return http<ErpRow>({ url: `/approval/templates/${resolveId(templateId)}`, method: 'GET' }).then((row) => ({
    xml: String(row.bpmnXml ?? row.xml ?? row.draftBpmnXml ?? ''),
  }));
}
