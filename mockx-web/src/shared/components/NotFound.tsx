import { Box, Button, Container, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useI18n } from "../../i18n";
import { Logo } from "../../components/Minimal";
import { usePageTitle } from "../../shared/usePageTitle";

/**
 * 404 页——移植自 material-kit-react (MIT) sections/error/not-found-view.tsx：
 * Logo 固定左上、整页居中 h3 + 副文 + 404 插画 + 深色 inherit 大按钮（pro 同款）。
 * 插画为内联 SVG（404 字样随插画呈现，e2e 以 "404"/"页面不存在" 文本锚定）。
 */
export function NotFound() {
  const { t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Page not found"));
  return (
    <>
      <Logo sx={{ position: "fixed", top: 20, left: 20, width: 96, height: 32 }} />
      <Container
        sx={{
          py: 10,
          minHeight: "100vh",
          display: "flex",
          alignItems: "center",
          flexDirection: "column",
          justifyContent: "center",
        }}
      >
        <Typography variant="h3" sx={{ mb: 2 }}>
          {t("Sorry, page not found!")}
        </Typography>

        <Typography sx={{ color: "text.secondary", maxWidth: 480, textAlign: "center" }}>
          {t("Sorry, we couldn\u2019t find the page you\u2019re looking for. Perhaps you\u2019ve mistyped the URL? Be sure to check your spelling.")}
        </Typography>

        <Box
          component="svg"
          viewBox="0 0 480 280"
          fill="none"
          xmlns="http://www.w3.org/2000/svg"
          sx={{ width: 400, height: "auto", my: { xs: 5, sm: 8 } }}
        >
          {/* 云底（primary@8% + 描边 divider），pro 插画同构 */}
          <ellipse cx="240" cy="228" rx="200" ry="42" fill="#00A76F" fillOpacity="0.08" />
          <path
            d="M96 190c-26 0-46-18-46-40 0-20 15-36 35-39 5-32 33-56 66-56 30 0 55 19 63 45 5-2 11-3 17-3 24 0 43 18 43 40s-19 41-43 41H96Z"
            fill="#00A76F"
            fillOpacity="0.16"
            stroke="#919EAB"
            strokeOpacity="0.32"
            strokeWidth="2"
          />
          {/* 404 主字（墨色 800） */}
          <text
            x="240"
            y="180"
            textAnchor="middle"
            fontFamily="Barlow, 'Public Sans', sans-serif"
            fontSize="96"
            fontWeight="800"
            fill="#1C252E"
          >
            404
          </text>
          {/* 点缀圆点 */}
          <circle cx="88" cy="96" r="6" fill="#00A76F" fillOpacity="0.48" />
          <circle cx="404" cy="120" r="8" fill="#FFAB00" fillOpacity="0.48" />
          <circle cx="380" cy="72" r="5" fill="#919EAB" fillOpacity="0.48" />
        </Box>

        <Button onClick={() => nav("/servers")} size="large" variant="contained" color="inherit">
          {t("Back to home")}
        </Button>
      </Container>
    </>
  );
}
