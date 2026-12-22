#!/usr/bin/env bash
set -euo pipefail

# 版本迭代脚本：统一修改 snail-platform-bom 中的项目版本或业务服务版本。
# 版本号只维护在 snail-platform-bom/pom.xml 的 properties 中，各模块 POM 通过属性引用版本。
#
# 用法:
#   bump-version.sh list
#   bump-version.sh project <version>
#   bump-version.sh service <service-id|service-alias> <version>

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BOM_FILE="$ROOT_DIR/snail-platform-bom/pom.xml"

usage() {
    cat <<'EOF'
用法:
  bump-version.sh list
      查看当前项目版本与所有业务服务版本
  bump-version.sh project <version>
      迭代整个项目版本（<revision>：BOM/框架/装配模块使用）
  bump-version.sh service <service-id> <version>
      迭代指定业务服务版本（同一服务 api/core/starter 共用）

业务服务标识示例:
  snail-platform-gateway / snail-platform-iam / snail-platform-hrm / snail-platform-mdm
  snail-platform-ipaas / snail-platform-data
  snail-erp-sales / snail-erp-purchase / snail-erp-inventory / snail-erp-manufacture
  snail-erp-finance / snail-erp-scm / snail-erp-wms / snail-erp-mom
  snail-erp-approval / snail-erp-common / snail-erp-integration-adapter
  snail-erp-bff-admin / snail-erp-bff-mobile

版本格式: x.y.z 或 x.y.z-<suffix>，例如 1.2.0、1.2.0-SNAPSHOT
EOF
}

validate_version() {
    local version="$1"
    if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?(\+[0-9A-Za-z.-]+)?$ ]]; then
        echo "错误: 非法版本号 '$version'，应为 x.y.z 或 x.y.z-suffix（如 1.2.0-SNAPSHOT）" >&2
        exit 1
    fi
}

resolve_service_property() {
    case "$1" in
        snail-platform-gateway|gateway)
            echo "snail.platform.gateway.version" ;;
        snail-platform-iam|iam)
            echo "snail.platform.iam.version" ;;
        snail-platform-hrm|hrm)
            echo "snail.platform.hrm.version" ;;
        snail-platform-mdm|mdm)
            echo "snail.platform.mdm.version" ;;
        snail-platform-ipaas|ipaas)
            echo "snail.platform.ipaas.version" ;;
        snail-platform-data|data)
            echo "snail.platform.data.version" ;;
        snail-erp-sales|sales)
            echo "snail.erp.sales.version" ;;
        snail-erp-purchase|purchase)
            echo "snail.erp.purchase.version" ;;
        snail-erp-inventory|inventory)
            echo "snail.erp.inventory.version" ;;
        snail-erp-manufacture|manufacture)
            echo "snail.erp.manufacture.version" ;;
        snail-erp-finance|finance)
            echo "snail.erp.finance.version" ;;
        snail-erp-scm|scm)
            echo "snail.erp.scm.version" ;;
        snail-erp-wms|wms)
            echo "snail.erp.wms.version" ;;
        snail-erp-mom|mom)
            echo "snail.erp.mom.version" ;;
        snail-erp-approval|approval)
            echo "snail.erp.approval.version" ;;
        snail-erp-common|common)
            echo "snail.erp.common.version" ;;
        snail-erp-integration-adapter|integration-adapter)
            echo "snail.erp.integration.adapter.version" ;;
        snail-erp-bff-admin|bff-admin)
            echo "snail.erp.bff.admin.version" ;;
        snail-erp-bff-mobile|bff-mobile)
            echo "snail.erp.bff.mobile.version" ;;
        *)
            return 1 ;;
    esac
}

update_property() {
    local prop="$1"
    local version="$2"
    local pattern="<${prop}>[^<]*</${prop}>"

    if [[ ! -f "$BOM_FILE" ]]; then
        echo "错误: 未找到 $BOM_FILE" >&2
        exit 1
    fi
    if [[ "$(grep -c "<${prop}>" "$BOM_FILE")" -ne 1 ]]; then
        echo "错误: BOM 中未找到唯一的版本属性 <${prop}>" >&2
        exit 1
    fi

    local tmp_file
    tmp_file="$(mktemp)"
    sed "s|${pattern}|<${prop}>${version}</${prop}>|" "$BOM_FILE" > "$tmp_file"
    mv "$tmp_file" "$BOM_FILE"

    echo "已更新 ${prop} = ${version}"
    echo "提示: 可运行 mvn -B validate 验证工程版本配置"
}

print_list() {
    echo "项目版本（revision）:"
    grep -oE "<revision>[^<]*</revision>" "$BOM_FILE" | head -1 | sed -E 's/<\/?revision>//g' | sed 's/^/  /'
    echo "业务服务版本:"
    grep -oE "<snail\.(platform|erp)\.[^>]+\.version>[^<]*</snail\.(platform|erp)\.[^>]+\.version>" "$BOM_FILE" \
        | sed -E 's/<([^>]+)>([^<]+)<\/[^>]+>/\1 = \2/' 
}

main() {
    if [[ $# -lt 1 ]]; then
        usage >&2
        exit 1
    fi

    case "$1" in
        list)
            print_list ;;
        project)
            if [[ $# -ne 2 ]]; then
                usage >&2
                exit 1
            fi
            validate_version "$2"
            update_property "revision" "$2" ;;
        service)
            if [[ $# -ne 3 ]]; then
                usage >&2
                exit 1
            fi
            local prop
            if ! prop="$(resolve_service_property "$2")"; then
                echo "错误: 未识别的业务服务标识 '$2'" >&2
                echo "可通过 bump-version.sh list 查看支持的服务" >&2
                exit 1
            fi
            validate_version "$3"
            update_property "$prop" "$3" ;;
        -h|--help|help)
            usage ;;
        *)
            echo "错误: 未知命令 '$1'" >&2
            usage >&2
            exit 1 ;;
    esac
}

main "$@"
