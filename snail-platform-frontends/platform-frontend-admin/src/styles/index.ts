import 'element-plus/dist/index.css';
import 'element-plus/theme-chalk/dark/css-vars.css';
// 全站统一 Flow Design Tokens（V2.0 §3）；旧 tokens.scss 已迁移至 @snail/platform-ui
import '@snail/platform-ui/styles/tokens.css';
import './components.scss';
import './layout.scss';
// Flow 视觉层最后引入，覆盖旧组件层的差异细节（V2.0 §5-§7）
import '@snail/platform-ui/styles/flow.css';
